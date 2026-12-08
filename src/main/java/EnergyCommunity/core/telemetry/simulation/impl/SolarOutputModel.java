package EnergyCommunity.core.telemetry.simulation.impl;

import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;
import EnergyCommunity.core.telemetry.provider.SolarRadiationProvider;

import java.time.Instant;
import java.util.Objects;

/**
 * Converts predicted or instantaneous solar irradiance (W/m^2) into rooftop
 * PV AC output (kW) scaled by each house's effective solar capacity.
 */
public class SolarOutputModel {

    private static final double STC_IRRADIANCE_WM2 = 1000.0;
    private static final double DEFAULT_LATITUDE = 45.7489;
    private static final double DEFAULT_LONGITUDE = 21.2087;

    private final SolarRadiationProvider solarRadiationProvider;

    public SolarOutputModel(SolarRadiationProvider solarRadiationProvider) {
        this.solarRadiationProvider = Objects.requireNonNull(
                solarRadiationProvider, "solarRadiationProvider must not be null");
    }

    public double computeSolarOutputKw(HouseSimulationProfile profile, Instant atTime) {
        if (profile == null || profile.hardware() == null) {
            return 0.0;
        }
        HouseHardwareConfig hw = profile.hardware();
        double effectiveKwp = (profile.effectiveSolarCapacityKw() > 0.0)
                ? profile.effectiveSolarCapacityKw()
                : Math.max(0.0, hw.totalSolarCapacityKw());
        if (effectiveKwp <= 0.0) {
            return 0.0;
        }

        double lat = (hw.latitude() != null) ? hw.latitude() : DEFAULT_LATITUDE;
        double lon = (hw.longitude() != null) ? hw.longitude() : DEFAULT_LONGITUDE;
        Instant timestamp = (atTime != null) ? atTime : Instant.now();

        double irradianceWm2 = Math.max(0.0, solarRadiationProvider.getInstantaneousRadiation(lat, lon, timestamp));
        double rawKw = effectiveKwp * (irradianceWm2 / STC_IRRADIANCE_WM2);
        double clampedKw = Math.min(effectiveKwp * 1.1, Math.max(0.0, rawKw));
        return round3(clampedKw);
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}

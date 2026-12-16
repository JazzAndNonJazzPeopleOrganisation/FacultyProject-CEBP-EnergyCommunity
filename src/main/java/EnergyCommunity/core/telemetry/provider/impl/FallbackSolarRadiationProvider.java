package EnergyCommunity.core.telemetry.provider.impl;

import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.provider.SolarRadiationProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Decorator combining an optional external {@link SolarRadiationProvider} (e.g., Open-Meteo)
 * with a deterministic {@link DiurnalSolarRadiationProvider} fallback.
 */
public class FallbackSolarRadiationProvider implements SolarRadiationProvider {

    private static final Logger log = LoggerFactory.getLogger(FallbackSolarRadiationProvider.class);

    private final SolarRadiationProvider primary;
    private final SolarRadiationProvider fallback;
    private final boolean primaryEnabled;

    public FallbackSolarRadiationProvider(
            SolarRadiationProvider primary,
            SolarRadiationProvider fallback,
            boolean primaryEnabled) {
        this.primary = primary;
        this.fallback = Objects.requireNonNull(fallback, "fallback SolarRadiationProvider must not be null");
        this.primaryEnabled = primaryEnabled && primary != null;
    }

    @Override
    public List<ForecastPoint> getSolarRadiationForecast(
            Double latitude, Double longitude, Instant fromTime, int horizonHours) {
        if (primaryEnabled) {
            try {
                List<ForecastPoint> points = primary.getSolarRadiationForecast(latitude, longitude, fromTime, horizonHours);
                if (points != null && !points.isEmpty()) {
                    return points;
                }
            } catch (RuntimeException ex) {
                log.debug("Primary solar provider failed ({}); falling back to diurnal model.", ex.getMessage());
            }
        }
        return fallback.getSolarRadiationForecast(latitude, longitude, fromTime, horizonHours);
    }

    @Override
    public double getInstantaneousRadiation(Double latitude, Double longitude, Instant atTime) {
        if (primaryEnabled) {
            try {
                return primary.getInstantaneousRadiation(latitude, longitude, atTime);
            } catch (RuntimeException ex) {
                log.debug("Primary solar instantaneous query failed ({}); falling back to diurnal model.", ex.getMessage());
            }
        }
        return fallback.getInstantaneousRadiation(latitude, longitude, atTime);
    }
}

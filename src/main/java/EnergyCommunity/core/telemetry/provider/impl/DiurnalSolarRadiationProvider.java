package EnergyCommunity.core.telemetry.provider.impl;

import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.provider.SolarRadiationProvider;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic mathematical diurnal solar irradiance model computing predicted
 * irradiance (W/m^2) from geographic coordinates, day of year, and solar hour angle.
 */
public class DiurnalSolarRadiationProvider implements SolarRadiationProvider {

    private static final double DEFAULT_LAT = 45.7489;
    private static final double DEFAULT_LON = 21.2087;
    private static final double DEFAULT_PEAK_WM2 = 950.0;

    private final double peakIrradianceWm2;

    public DiurnalSolarRadiationProvider() {
        this(DEFAULT_PEAK_WM2);
    }

    public DiurnalSolarRadiationProvider(double peakIrradianceWm2) {
        this.peakIrradianceWm2 = (peakIrradianceWm2 > 0.0) ? peakIrradianceWm2 : DEFAULT_PEAK_WM2;
    }

    @Override
    public List<ForecastPoint> getSolarRadiationForecast(
            Double latitude, Double longitude, Instant fromTime, int horizonHours) {
        int hours = Math.max(1, horizonHours);
        Instant start = (fromTime != null ? fromTime : Instant.now()).truncatedTo(ChronoUnit.HOURS);

        List<ForecastPoint> points = new ArrayList<>(hours);
        for (int i = 0; i < hours; i++) {
            Instant target = start.plus(i, ChronoUnit.HOURS);
            double irradiance = getInstantaneousRadiation(latitude, longitude, target);
            points.add(new ForecastPoint(target, irradiance, 0.0));
        }
        return List.copyOf(points);
    }

    @Override
    public double getInstantaneousRadiation(Double latitude, Double longitude, Instant atTime) {
        double lat = (latitude != null) ? latitude : DEFAULT_LAT;
        double lon = (longitude != null) ? longitude : DEFAULT_LON;
        Instant timestamp = (atTime != null) ? atTime : Instant.now();

        ZonedDateTime utc = timestamp.atZone(ZoneOffset.UTC);
        int dayOfYear = utc.getDayOfYear();
        double utcHours = utc.getHour() + (utc.getMinute() / 60.0) + (utc.getSecond() / 3600.0);

        double declinationRad = Math.toRadians(23.44 * Math.sin(Math.toRadians((360.0 / 365.0) * (dayOfYear - 81))));
        double solarTimeHours = utcHours + (lon / 15.0);
        double hourAngleRad = Math.toRadians(15.0 * (solarTimeHours - 12.0));
        double latRad = Math.toRadians(lat);

        double sinElevation = Math.sin(latRad) * Math.sin(declinationRad)
                + Math.cos(latRad) * Math.cos(declinationRad) * Math.cos(hourAngleRad);

        if (sinElevation <= 0.0) {
            return 0.0;
        }
        double rawWm2 = peakIrradianceWm2 * Math.pow(sinElevation, 1.15);
        return Math.round(rawWm2 * 10.0) / 10.0;
    }
}

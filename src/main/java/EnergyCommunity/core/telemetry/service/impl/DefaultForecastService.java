package EnergyCommunity.core.telemetry.service.impl;

import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.config.TelemetryForecastProperties;
import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.model.ForecastResponse;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.provider.EnergyTariffProvider;
import EnergyCommunity.core.telemetry.provider.SolarRadiationProvider;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.service.ForecastService;
import EnergyCommunity.core.telemetry.service.HouseNotFoundException;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Combines solar radiation and dynamic tariff providers into 24-hour forecasts
 * and caches results inside the secondary {@link TelemetryProjectionRepository}.
 */
public class DefaultForecastService implements ForecastService {

    private static final int HORIZON_HOURS = 24;

    private final SolarRadiationProvider solarProvider;
    private final EnergyTariffProvider tariffProvider;
    private final TelemetryProjectionRepository projectionRepository;
    private final HouseConfigurationProvider configProvider;
    private final TelemetryForecastProperties properties;
    private final Clock clock;

    public DefaultForecastService(
            SolarRadiationProvider solarProvider,
            EnergyTariffProvider tariffProvider,
            TelemetryProjectionRepository projectionRepository,
            HouseConfigurationProvider configProvider,
            TelemetryForecastProperties properties,
            Clock clock) {
        this.solarProvider = Objects.requireNonNull(solarProvider, "solarProvider must not be null");
        this.tariffProvider = Objects.requireNonNull(tariffProvider, "tariffProvider must not be null");
        this.projectionRepository = Objects.requireNonNull(projectionRepository, "projectionRepository must not be null");
        this.configProvider = configProvider;
        this.properties = (properties != null) ? properties : new TelemetryForecastProperties();
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public ForecastResponse get24HourForecast(Double latitude, Double longitude) {
        validateCoordinates(latitude, longitude);
        Optional<ForecastResponse> cached = projectionRepository.findCachedForecast(latitude, longitude);
        if (cached.isPresent()) {
            return cached.get();
        }
        ForecastResponse computed = buildForecast(latitude, longitude, properties.getDefaultRegionName());
        projectionRepository.cacheForecast(latitude, longitude, computed);
        return computed;
    }

    @Override
    public ForecastResponse get24HourForecastForHouse(Long houseId) {
        if (houseId == null || configProvider == null) {
            throw new HouseNotFoundException(houseId);
        }
        HouseHardwareConfig config = configProvider.getHouseConfiguration(houseId)
                .orElseThrow(() -> new HouseNotFoundException(houseId));

        ForecastResponse base = get24HourForecast(config.latitude(), config.longitude());
        String regionName = (config.name() != null && !config.name().isBlank())
                ? config.name()
                : base.regionName();
        return new ForecastResponse(
                base.latitude(),
                base.longitude(),
                regionName,
                base.generatedAt(),
                base.horizonHours(),
                base.points()
        );
    }

    private ForecastResponse buildForecast(Double latitude, Double longitude, String regionName) {
        Instant now = Instant.now(clock);
        Instant startHour = now.truncatedTo(ChronoUnit.HOURS);

        List<ForecastPoint> solarPoints = solarProvider.getSolarRadiationForecast(
                latitude, longitude, startHour, HORIZON_HOURS
        );
        List<ForecastPoint> tariffPoints = tariffProvider.getTariffForecast(startHour, HORIZON_HOURS);

        List<ForecastPoint> combined = mergeHourlyPoints(startHour, solarPoints, tariffPoints);
        return new ForecastResponse(
                latitude,
                longitude,
                regionName,
                now,
                HORIZON_HOURS,
                combined
        );
    }

    private static List<ForecastPoint> mergeHourlyPoints(
            Instant startHour,
            List<ForecastPoint> solarPoints,
            List<ForecastPoint> tariffPoints) {
        List<ForecastPoint> combined = new ArrayList<>(HORIZON_HOURS);
        for (int i = 0; i < HORIZON_HOURS; i++) {
            Instant slot = startHour.plus(i, ChronoUnit.HOURS);
            double irradiance = (solarPoints != null && i < solarPoints.size())
                    ? solarPoints.get(i).solarRadiationWm2()
                    : 0.0;
            double price = (tariffPoints != null && i < tariffPoints.size())
                    ? tariffPoints.get(i).pricePerKwh()
                    : 0.20;
            combined.add(new ForecastPoint(slot, irradiance, price));
        }
        return List.copyOf(combined);
    }

    private static void validateCoordinates(Double latitude, Double longitude) {
        if (latitude == null || longitude == null
                || latitude.isNaN() || longitude.isNaN()
                || latitude < -90.0 || latitude > 90.0
                || longitude < -180.0 || longitude > 180.0) {
            throw new IllegalArgumentException("Invalid latitude or longitude");
        }
    }
}

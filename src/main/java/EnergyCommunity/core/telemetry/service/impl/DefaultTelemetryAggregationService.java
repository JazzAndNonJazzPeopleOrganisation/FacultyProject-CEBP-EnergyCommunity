package EnergyCommunity.core.telemetry.service.impl;

import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.model.AggregatedMetricsResponse;
import EnergyCommunity.core.telemetry.model.PowerSample;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.TelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.service.HouseNotFoundException;
import EnergyCommunity.core.telemetry.service.TelemetryAggregationService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Computes rolling consumption, peak demand, solar production, and net energy
 * balance statistics from {@link TelemetryTimeSeriesRepository} samples.
 */
public class DefaultTelemetryAggregationService implements TelemetryAggregationService {

    private static final double SECONDS_PER_HOUR = 3600.0;
    private static final double MAX_STEP_HOURS = 1.0;
    private static final double DEFAULT_SINGLE_SAMPLE_HOURS = 5.0 / SECONDS_PER_HOUR;

    private final TelemetryTimeSeriesRepository timeSeriesRepository;
    private final TelemetryProjectionRepository projectionRepository;
    private final HouseConfigurationProvider configProvider;
    private final Clock clock;

    public DefaultTelemetryAggregationService(
            TelemetryTimeSeriesRepository timeSeriesRepository,
            TelemetryProjectionRepository projectionRepository,
            HouseConfigurationProvider configProvider,
            Clock clock) {
        this.timeSeriesRepository = Objects.requireNonNull(timeSeriesRepository, "timeSeriesRepository must not be null");
        this.projectionRepository = projectionRepository;
        this.configProvider = configProvider;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public AggregatedMetricsResponse getAggregatedMetrics(Long houseId, Instant from, Instant to) {
        if (houseId == null) {
            throw new HouseNotFoundException(null);
        }
        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("Invalid aggregation time window");
        }

        List<PowerSample> samples = timeSeriesRepository.findSamples(houseId, from, to);
        if (samples.isEmpty() && !houseExists(houseId)) {
            throw new HouseNotFoundException(houseId);
        }
        return aggregateSamples(houseId, samples, from, to);
    }

    @Override
    public AggregatedMetricsResponse getDailyMetrics(Long houseId) {
        Instant end = Instant.now(clock);
        Instant start = end.minus(Duration.ofHours(24));
        return getAggregatedMetrics(houseId, start, end);
    }

    private boolean houseExists(Long houseId) {
        boolean inProjection = projectionRepository != null
                && projectionRepository.findHouseStatusById(houseId).isPresent();
        if (inProjection) {
            return true;
        }
        return configProvider != null && configProvider.getHouseConfiguration(houseId).isPresent();
    }

    private static AggregatedMetricsResponse aggregateSamples(
            Long houseId, List<PowerSample> samples, Instant from, Instant to) {
        if (samples.isEmpty()) {
            return new AggregatedMetricsResponse(houseId, 0.0, 0.0, 0.0, 0.0, 0.0, from, to);
        }

        double sumConsumptionKw = 0.0;
        double peakConsumptionKw = 0.0;
        double totalConsumptionKwh = 0.0;
        double totalSolarKwh = 0.0;

        for (int i = 0; i < samples.size(); i++) {
            PowerSample current = samples.get(i);
            double loadKw = Math.max(0.0, current.consumptionKw());
            double solarKw = Math.max(0.0, current.solarProductionKw());

            sumConsumptionKw += loadKw;
            if (loadKw > peakConsumptionKw) {
                peakConsumptionKw = loadKw;
            }

            double stepHours = resolveStepHours(samples, i);
            totalConsumptionKwh += loadKw * stepHours;
            totalSolarKwh += solarKw * stepHours;
        }

        double avgConsumptionKw = sumConsumptionKw / samples.size();
        double netBalanceKwh = totalSolarKwh - totalConsumptionKwh;

        return new AggregatedMetricsResponse(
                houseId,
                round3(avgConsumptionKw),
                round3(peakConsumptionKw),
                round3(totalConsumptionKwh),
                round3(totalSolarKwh),
                round3(netBalanceKwh),
                from,
                to
        );
    }

    private static double resolveStepHours(List<PowerSample> samples, int index) {
        if (samples.size() == 1) {
            return DEFAULT_SINGLE_SAMPLE_HOURS;
        }
        if (index < samples.size() - 1) {
            long millis = Duration.between(samples.get(index).timestamp(), samples.get(index + 1).timestamp()).toMillis();
            double hours = Math.max(0.0, millis) / (SECONDS_PER_HOUR * 1000.0);
            return Math.min(hours, MAX_STEP_HOURS);
        }
        long prevMillis = Duration.between(samples.get(index - 1).timestamp(), samples.get(index).timestamp()).toMillis();
        double prevHours = Math.max(0.0, prevMillis) / (SECONDS_PER_HOUR * 1000.0);
        return Math.min(prevHours > 0.0 ? prevHours : DEFAULT_SINGLE_SAMPLE_HOURS, MAX_STEP_HOURS);
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}

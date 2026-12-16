package EnergyCommunity.core.telemetry.repository.impl;

import EnergyCommunity.core.telemetry.model.PowerSample;
import EnergyCommunity.core.telemetry.repository.TelemetryTimeSeriesRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe in-memory rolling time-series store implementing {@link TelemetryTimeSeriesRepository}.
 */
public class InMemoryTelemetryTimeSeriesRepository implements TelemetryTimeSeriesRepository {

    private static final Duration DEFAULT_RETENTION = Duration.ofHours(48);
    private static final int DEFAULT_MAX_SAMPLES_PER_HOUSE = 20_000;

    private final Map<Long, CopyOnWriteArrayList<PowerSample>> seriesByHouse = new ConcurrentHashMap<>();
    private final Duration retention;
    private final int maxSamplesPerHouse;

    public InMemoryTelemetryTimeSeriesRepository() {
        this(DEFAULT_RETENTION, DEFAULT_MAX_SAMPLES_PER_HOUSE);
    }

    public InMemoryTelemetryTimeSeriesRepository(Duration retention, int maxSamplesPerHouse) {
        this.retention = (retention != null && !retention.isNegative() && !retention.isZero())
                ? retention
                : DEFAULT_RETENTION;
        this.maxSamplesPerHouse = (maxSamplesPerHouse > 0) ? maxSamplesPerHouse : DEFAULT_MAX_SAMPLES_PER_HOUSE;
    }

    @Override
    public void appendSample(PowerSample sample) {
        if (sample == null || sample.houseId() == null || sample.timestamp() == null) {
            return;
        }
        CopyOnWriteArrayList<PowerSample> bucket = seriesByHouse.computeIfAbsent(
                sample.houseId(),
                id -> new CopyOnWriteArrayList<>()
        );
        bucket.add(sample);
        enforceBounds(sample.houseId(), bucket, sample.timestamp().minus(retention));
    }

    @Override
    public List<PowerSample> findSamples(Long houseId, Instant from, Instant to) {
        if (houseId == null || from == null || to == null || from.isAfter(to)) {
            return List.of();
        }
        List<PowerSample> bucket = seriesByHouse.get(houseId);
        if (bucket == null || bucket.isEmpty()) {
            return List.of();
        }
        return bucket.stream()
                .filter(sample -> !sample.timestamp().isBefore(from) && !sample.timestamp().isAfter(to))
                .sorted(Comparator.comparing(PowerSample::timestamp))
                .toList();
    }

    @Override
    public void pruneSamplesOlderThan(Long houseId, Instant cutoff) {
        if (houseId == null || cutoff == null) {
            return;
        }
        CopyOnWriteArrayList<PowerSample> bucket = seriesByHouse.get(houseId);
        if (bucket != null) {
            bucket.removeIf(sample -> sample.timestamp().isBefore(cutoff));
        }
    }

    private void enforceBounds(Long houseId, CopyOnWriteArrayList<PowerSample> bucket, Instant cutoff) {
        pruneSamplesOlderThan(houseId, cutoff);
        int overflow = bucket.size() - maxSamplesPerHouse;
        if (overflow > 0) {
            bucket.subList(0, Math.min(overflow, bucket.size())).clear();
        }
    }
}

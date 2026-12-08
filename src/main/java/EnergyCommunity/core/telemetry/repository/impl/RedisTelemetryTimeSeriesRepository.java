package EnergyCommunity.core.telemetry.repository.impl;

import EnergyCommunity.core.telemetry.model.PowerSample;
import EnergyCommunity.core.telemetry.repository.TelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.util.TelemetryJsonCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Redis Sorted-Set ({@code ZSET}) implementation of {@link TelemetryTimeSeriesRepository}.
 * Stores JSON-encoded {@link PowerSample} entries scored by epoch milliseconds for
 * efficient time-window range queries and automatic retention pruning.
 */
public class RedisTelemetryTimeSeriesRepository implements TelemetryTimeSeriesRepository {

    private static final Logger log = LoggerFactory.getLogger(RedisTelemetryTimeSeriesRepository.class);

    private final TelemetryRedisClient redisClient;
    private final TelemetryRedisKeys keys;
    private final Duration retentionWindow;
    private final TelemetryTimeSeriesRepository fallbackRepository;
    private final boolean fallbackEnabled;

    public RedisTelemetryTimeSeriesRepository(
            StringRedisTemplate redisTemplate,
            TelemetryRedisKeys keys,
            Duration retentionWindow,
            TelemetryTimeSeriesRepository fallbackRepository,
            boolean fallbackEnabled) {
        this(new SpringTelemetryRedisClient(redisTemplate), keys, retentionWindow, fallbackRepository, fallbackEnabled);
    }

    public RedisTelemetryTimeSeriesRepository(
            TelemetryRedisClient redisClient,
            TelemetryRedisKeys keys,
            Duration retentionWindow,
            TelemetryTimeSeriesRepository fallbackRepository,
            boolean fallbackEnabled) {
        this.redisClient = Objects.requireNonNull(redisClient, "redisClient must not be null");
        this.keys = (keys != null) ? keys : new TelemetryRedisKeys();
        this.retentionWindow = (retentionWindow != null && !retentionWindow.isNegative() && !retentionWindow.isZero())
                ? retentionWindow
                : Duration.ofHours(48);
        this.fallbackRepository = (fallbackRepository != null)
                ? fallbackRepository
                : new InMemoryTelemetryTimeSeriesRepository(this.retentionWindow, 20_000);
        this.fallbackEnabled = fallbackEnabled;
    }

    @Override
    public void appendSample(PowerSample sample) {
        if (sample == null || sample.houseId() == null || sample.timestamp() == null) {
            return;
        }
        fallbackRepository.appendSample(sample);
        try {
            String key = keys.timeSeriesKey(sample.houseId());
            double score = sample.timestamp().toEpochMilli();
            redisClient.zSetAdd(key, TelemetryJsonCodec.toJson(sample), score);
            pruneSamplesOlderThan(sample.houseId(), sample.timestamp().minus(retentionWindow));
        } catch (RuntimeException ex) {
            handleRedisException("appendSample", ex);
        }
    }

    @Override
    public List<PowerSample> findSamples(Long houseId, Instant from, Instant to) {
        if (houseId == null || from == null || to == null || from.isAfter(to)) {
            return List.of();
        }
        try {
            Set<String> rawEntries = redisClient.zSetRangeByScore(
                    keys.timeSeriesKey(houseId),
                    from.toEpochMilli(),
                    to.toEpochMilli()
            );
            if (rawEntries == null || rawEntries.isEmpty()) {
                return List.of();
            }
            return rawEntries.stream()
                    .map(json -> TelemetryJsonCodec.fromJson(json, PowerSample.class))
                    .sorted(Comparator.comparing(PowerSample::timestamp))
                    .toList();
        } catch (RuntimeException ex) {
            handleRedisException("findSamples", ex);
            return fallbackRepository.findSamples(houseId, from, to);
        }
    }

    @Override
    public void pruneSamplesOlderThan(Long houseId, Instant cutoff) {
        if (houseId == null || cutoff == null) {
            return;
        }
        fallbackRepository.pruneSamplesOlderThan(houseId, cutoff);
        try {
            double maxScoreExclusive = cutoff.toEpochMilli() - 1.0;
            redisClient.zSetRemoveRangeByScore(
                    keys.timeSeriesKey(houseId),
                    Double.NEGATIVE_INFINITY,
                    maxScoreExclusive
            );
        } catch (RuntimeException ex) {
            handleRedisException("pruneSamplesOlderThan", ex);
        }
    }

    private void handleRedisException(String operation, RuntimeException ex) {
        if (!fallbackEnabled) {
            throw ex;
        }
        log.debug("Redis time-series '{}' failed ({}); serving via in-memory fallback.", operation, ex.getMessage());
    }
}

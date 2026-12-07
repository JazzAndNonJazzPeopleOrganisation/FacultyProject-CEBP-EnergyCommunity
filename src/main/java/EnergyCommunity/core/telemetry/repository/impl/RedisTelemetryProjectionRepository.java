package EnergyCommunity.core.telemetry.repository.impl;

import EnergyCommunity.core.telemetry.model.ForecastResponse;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.util.TelemetryJsonCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Primary Redis-backed implementation of {@link TelemetryProjectionRepository}.
 * <p>
 * Persists live household telemetry snapshots, user-to-house indexes, EV proximity
 * flags, and TTL-expiring 24-hour forecasts in Redis while maintaining a synchronized
 * in-memory fallback projection so the service degrades gracefully if Redis is unreachable.
 */
public class RedisTelemetryProjectionRepository implements TelemetryProjectionRepository {

    private static final Logger log = LoggerFactory.getLogger(RedisTelemetryProjectionRepository.class);

    private final StringRedisTemplate redisTemplate;
    private final TelemetryRedisKeys keys;
    private final Duration forecastTtl;
    private final TelemetryProjectionRepository fallbackRepository;
    private final boolean fallbackEnabled;

    public RedisTelemetryProjectionRepository(
            StringRedisTemplate redisTemplate,
            TelemetryRedisKeys keys,
            Duration forecastTtl,
            TelemetryProjectionRepository fallbackRepository,
            boolean fallbackEnabled) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate must not be null");
        this.keys = (keys != null) ? keys : new TelemetryRedisKeys();
        this.forecastTtl = (forecastTtl != null && !forecastTtl.isNegative() && !forecastTtl.isZero())
                ? forecastTtl
                : Duration.ofMinutes(15);
        this.fallbackRepository = (fallbackRepository != null)
                ? fallbackRepository
                : new InMemoryTelemetryProjectionRepository();
        this.fallbackEnabled = fallbackEnabled;
    }

    public boolean isRedisReachable() {
        try {
            RedisConnectionFactory factory = redisTemplate.getConnectionFactory();
            if (factory == null) {
                return false;
            }
            try (RedisConnection connection = factory.getConnection()) {
                String pong = connection.ping();
                return pong != null && !pong.isBlank();
            }
        } catch (RuntimeException ex) {
            return false;
        }
    }

    @Override
    public void saveHouseStatus(HouseStatusResponse snapshot) {
        if (snapshot == null || snapshot.houseId() == null) {
            return;
        }
        fallbackRepository.saveHouseStatus(snapshot);
        try {
            writeSnapshotToRedis(snapshot);
        } catch (RuntimeException ex) {
            handleRedisException("saveHouseStatus", ex);
        }
    }

    @Override
    public Optional<HouseStatusResponse> findHouseStatusById(Long houseId) {
        if (houseId == null) {
            return Optional.empty();
        }
        try {
            String raw = redisTemplate.opsForValue().get(keys.houseStatusKey(houseId));
            if (raw != null && !raw.isBlank()) {
                return Optional.of(TelemetryJsonCodec.fromJson(raw, HouseStatusResponse.class));
            }
            return Optional.empty();
        } catch (RuntimeException ex) {
            handleRedisException("findHouseStatusById", ex);
            return fallbackRepository.findHouseStatusById(houseId);
        }
    }

    @Override
    public Optional<HouseStatusResponse> findHouseStatusByUserId(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        try {
            String houseIdStr = redisTemplate.opsForValue().get(keys.userHouseKey(userId));
            if (houseIdStr != null && !houseIdStr.isBlank()) {
                return findHouseStatusById(Long.parseLong(houseIdStr.trim()));
            }
            return findAllFromRedis().stream()
                    .filter(s -> userId.equals(s.userId()))
                    .findFirst();
        } catch (RuntimeException ex) {
            handleRedisException("findHouseStatusByUserId", ex);
            return fallbackRepository.findHouseStatusByUserId(userId);
        }
    }

    @Override
    public List<HouseStatusResponse> findAllHouseStatuses() {
        try {
            return findAllFromRedis();
        } catch (RuntimeException ex) {
            handleRedisException("findAllHouseStatuses", ex);
            return fallbackRepository.findAllHouseStatuses();
        }
    }

    @Override
    public void updateEvProximityStatus(Long houseId, boolean evApproachingHome) {
        if (houseId == null) {
            return;
        }
        fallbackRepository.updateEvProximityStatus(houseId, evApproachingHome);
        try {
            redisTemplate.opsForValue().set(keys.evProximityKey(houseId), Boolean.toString(evApproachingHome));
            updateExistingSnapshotProximityInRedis(houseId, evApproachingHome);
        } catch (RuntimeException ex) {
            handleRedisException("updateEvProximityStatus", ex);
        }
    }

    @Override
    public boolean isEvApproachingHome(Long houseId) {
        if (houseId == null) {
            return false;
        }
        try {
            String flag = redisTemplate.opsForValue().get(keys.evProximityKey(houseId));
            if (flag != null) {
                return Boolean.parseBoolean(flag);
            }
            return findHouseStatusById(houseId)
                    .map(HouseStatusResponse::evApproachingHome)
                    .orElse(false);
        } catch (RuntimeException ex) {
            handleRedisException("isEvApproachingHome", ex);
            return fallbackRepository.isEvApproachingHome(houseId);
        }
    }

    @Override
    public void cacheForecast(Double latitude, Double longitude, ForecastResponse forecast) {
        if (latitude == null || longitude == null || forecast == null) {
            return;
        }
        fallbackRepository.cacheForecast(latitude, longitude, forecast);
        try {
            String key = keys.forecastCacheKey(latitude, longitude);
            redisTemplate.opsForValue().set(key, TelemetryJsonCodec.toJson(forecast), forecastTtl);
        } catch (RuntimeException ex) {
            handleRedisException("cacheForecast", ex);
        }
    }

    @Override
    public Optional<ForecastResponse> findCachedForecast(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return Optional.empty();
        }
        try {
            String raw = redisTemplate.opsForValue().get(keys.forecastCacheKey(latitude, longitude));
            if (raw == null || raw.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(TelemetryJsonCodec.fromJson(raw, ForecastResponse.class));
        } catch (RuntimeException ex) {
            handleRedisException("findCachedForecast", ex);
            return fallbackRepository.findCachedForecast(latitude, longitude);
        }
    }

    private void writeSnapshotToRedis(HouseStatusResponse snapshot) {
        String houseIdText = String.valueOf(snapshot.houseId());
        redisTemplate.opsForValue().set(keys.houseStatusKey(snapshot.houseId()), TelemetryJsonCodec.toJson(snapshot));
        redisTemplate.opsForSet().add(keys.houseIndexKey(), houseIdText);
        redisTemplate.opsForValue().set(keys.evProximityKey(snapshot.houseId()), Boolean.toString(snapshot.evApproachingHome()));
        if (snapshot.userId() != null) {
            redisTemplate.opsForValue().set(keys.userHouseKey(snapshot.userId()), houseIdText);
        }
    }

    private void updateExistingSnapshotProximityInRedis(Long houseId, boolean evApproachingHome) {
        String statusKey = keys.houseStatusKey(houseId);
        String raw = redisTemplate.opsForValue().get(statusKey);
        if (raw == null || raw.isBlank()) {
            return;
        }
        HouseStatusResponse existing = TelemetryJsonCodec.fromJson(raw, HouseStatusResponse.class);
        HouseStatusResponse updated = new HouseStatusResponse(
                existing.houseId(),
                existing.userId(),
                existing.batteryLevelPercent(),
                existing.batteryCapacityKwh(),
                existing.currentConsumptionKw(),
                existing.currentSolarProductionKw(),
                evApproachingHome,
                Instant.now()
        );
        redisTemplate.opsForValue().set(statusKey, TelemetryJsonCodec.toJson(updated));
    }

    private List<HouseStatusResponse> findAllFromRedis() {
        Set<String> idMembers = redisTemplate.opsForSet().members(keys.houseIndexKey());
        if (idMembers == null || idMembers.isEmpty()) {
            return List.of();
        }
        List<HouseStatusResponse> snapshots = new ArrayList<>(idMembers.size());
        for (String idText : idMembers) {
            parseLongQuietly(idText)
                    .flatMap(this::readSnapshotDirectly)
                    .ifPresent(snapshots::add);
        }
        snapshots.sort(Comparator.comparing(HouseStatusResponse::houseId));
        return List.copyOf(snapshots);
    }

    private Optional<HouseStatusResponse> readSnapshotDirectly(Long houseId) {
        String raw = redisTemplate.opsForValue().get(keys.houseStatusKey(houseId));
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(TelemetryJsonCodec.fromJson(raw, HouseStatusResponse.class));
    }

    private static Optional<Long> parseLongQuietly(String value) {
        try {
            return (value == null || value.isBlank()) ? Optional.empty() : Optional.of(Long.parseLong(value.trim()));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    private void handleRedisException(String operation, RuntimeException ex) {
        if (!fallbackEnabled) {
            throw ex;
        }
        log.debug("Redis operation '{}' failed ({}); serving via in-memory fallback.", operation, ex.getMessage());
    }
}

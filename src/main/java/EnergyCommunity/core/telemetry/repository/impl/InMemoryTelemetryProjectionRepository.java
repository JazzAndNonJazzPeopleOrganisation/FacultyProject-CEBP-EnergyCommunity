package EnergyCommunity.core.telemetry.repository.impl;

import EnergyCommunity.core.telemetry.model.ForecastResponse;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory implementation of {@link TelemetryProjectionRepository}.
 * Serves pure-Java runtimes, deterministic unit tests, and resilient fallback
 * when an external Redis instance is unavailable.
 */
public class InMemoryTelemetryProjectionRepository implements TelemetryProjectionRepository {

    private static final Duration DEFAULT_FORECAST_TTL = Duration.ofMinutes(15);

    private final Map<Long, HouseStatusResponse> houseSnapshots = new ConcurrentHashMap<>();
    private final Map<Long, Long> userToHouseIndex = new ConcurrentHashMap<>();
    private final Map<Long, Boolean> evProximityFlags = new ConcurrentHashMap<>();
    private final Map<String, CachedForecast> forecastCache = new ConcurrentHashMap<>();

    private final Duration forecastTtl;
    private final Clock clock;

    public InMemoryTelemetryProjectionRepository() {
        this(DEFAULT_FORECAST_TTL, Clock.systemUTC());
    }

    public InMemoryTelemetryProjectionRepository(Duration forecastTtl, Clock clock) {
        this.forecastTtl = (forecastTtl != null && !forecastTtl.isNegative() && !forecastTtl.isZero())
                ? forecastTtl
                : DEFAULT_FORECAST_TTL;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public void saveHouseStatus(HouseStatusResponse snapshot) {
        if (snapshot == null || snapshot.houseId() == null) {
            return;
        }
        houseSnapshots.put(snapshot.houseId(), snapshot);
        evProximityFlags.put(snapshot.houseId(), snapshot.evApproachingHome());
        if (snapshot.userId() != null) {
            userToHouseIndex.put(snapshot.userId(), snapshot.houseId());
        }
    }

    @Override
    public Optional<HouseStatusResponse> findHouseStatusById(Long houseId) {
        if (houseId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(houseSnapshots.get(houseId));
    }

    @Override
    public Optional<HouseStatusResponse> findHouseStatusByUserId(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Long mappedHouseId = userToHouseIndex.get(userId);
        if (mappedHouseId != null) {
            Optional<HouseStatusResponse> mapped = findHouseStatusById(mappedHouseId);
            if (mapped.isPresent()) {
                return mapped;
            }
        }
        return houseSnapshots.values().stream()
                .filter(s -> userId.equals(s.userId()))
                .findFirst();
    }

    @Override
    public List<HouseStatusResponse> findAllHouseStatuses() {
        return houseSnapshots.values().stream()
                .sorted(Comparator.comparing(HouseStatusResponse::houseId))
                .toList();
    }

    @Override
    public void updateEvProximityStatus(Long houseId, boolean evApproachingHome) {
        if (houseId == null) {
            return;
        }
        evProximityFlags.put(houseId, evApproachingHome);
        houseSnapshots.computeIfPresent(houseId, (id, existing) -> new HouseStatusResponse(
                existing.houseId(),
                existing.userId(),
                existing.batteryLevelPercent(),
                existing.batteryCapacityKwh(),
                existing.currentConsumptionKw(),
                existing.currentSolarProductionKw(),
                evApproachingHome,
                Instant.now(clock)
        ));
    }

    @Override
    public boolean isEvApproachingHome(Long houseId) {
        if (houseId == null) {
            return false;
        }
        Boolean explicitFlag = evProximityFlags.get(houseId);
        if (explicitFlag != null) {
            return explicitFlag;
        }
        HouseStatusResponse snapshot = houseSnapshots.get(houseId);
        return snapshot != null && snapshot.evApproachingHome();
    }

    @Override
    public void cacheForecast(Double latitude, Double longitude, ForecastResponse forecast) {
        if (latitude == null || longitude == null || forecast == null) {
            return;
        }
        Instant expiresAt = Instant.now(clock).plus(forecastTtl);
        forecastCache.put(coordinateKey(latitude, longitude), new CachedForecast(forecast, expiresAt));
    }

    @Override
    public Optional<ForecastResponse> findCachedForecast(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return Optional.empty();
        }
        String key = coordinateKey(latitude, longitude);
        CachedForecast cached = forecastCache.get(key);
        if (cached == null) {
            return Optional.empty();
        }
        if (Instant.now(clock).isAfter(cached.expiresAt())) {
            forecastCache.remove(key, cached);
            return Optional.empty();
        }
        return Optional.of(cached.forecast());
    }

    private static String coordinateKey(Double latitude, Double longitude) {
        return String.format(Locale.ROOT, "%.4f:%.4f", latitude, longitude);
    }

    private record CachedForecast(ForecastResponse forecast, Instant expiresAt) {
    }
}

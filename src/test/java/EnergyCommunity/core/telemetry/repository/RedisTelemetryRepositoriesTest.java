package EnergyCommunity.core.telemetry.repository;

import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.model.ForecastResponse;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.model.PowerSample;
import EnergyCommunity.core.telemetry.repository.impl.InMemoryTelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.impl.InMemoryTelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.repository.impl.RedisTelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.impl.RedisTelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.repository.impl.TelemetryRedisClient;
import EnergyCommunity.core.telemetry.repository.impl.TelemetryRedisKeys;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RedisTelemetryRepositoriesTest {

    @Test
    void inMemoryProjectionSupportsSnapshotsEvOverridesAndForecastTtlExpiration() {
        AtomicReference<Instant> currentInstant = new AtomicReference<>(Instant.parse("2026-12-08T10:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentInstant.get();
            }
        };

        InMemoryTelemetryProjectionRepository repo = new InMemoryTelemetryProjectionRepository(
                Duration.ofMinutes(15), mutableClock
        );

        HouseStatusResponse snapshot = new HouseStatusResponse(
                1L, 10L, 72, 13.5, 2.1, 4.6, false, currentInstant.get()
        );
        repo.saveHouseStatus(snapshot);

        assertEquals(Optional.of(snapshot), repo.findHouseStatusById(1L));
        assertEquals(Optional.of(snapshot), repo.findHouseStatusByUserId(10L));
        assertEquals(1, repo.findAllHouseStatuses().size());
        assertFalse(repo.isEvApproachingHome(1L));

        repo.updateEvProximityStatus(1L, true);
        assertTrue(repo.isEvApproachingHome(1L));
        assertTrue(repo.findHouseStatusById(1L).orElseThrow().evApproachingHome());

        ForecastResponse forecast = new ForecastResponse(
                45.7489, 21.2087, "Timisoara", currentInstant.get(), 24,
                List.of(new ForecastPoint(currentInstant.get(), 610.0, 0.22))
        );
        repo.cacheForecast(45.74891, 21.20871, forecast);
        assertTrue(repo.findCachedForecast(45.74894, 21.20874).isPresent());

        currentInstant.set(currentInstant.get().plus(Duration.ofMinutes(16)));
        assertTrue(repo.findCachedForecast(45.7489, 21.2087).isEmpty());
    }

    @Test
    void redisProjectionPersistsKeysAndDegradesGracefullyWhenRedisOutageOccurs() {
        FakeTelemetryRedisClient fakeRedis = new FakeTelemetryRedisClient();
        TelemetryRedisKeys keys = new TelemetryRedisKeys("energy:telemetry");
        RedisTelemetryProjectionRepository repo = new RedisTelemetryProjectionRepository(
                fakeRedis, keys, Duration.ofMinutes(15), new InMemoryTelemetryProjectionRepository(), true
        );

        assertTrue(repo.isRedisReachable());

        Instant now = Instant.parse("2026-12-08T12:00:00Z");
        HouseStatusResponse status = new HouseStatusResponse(2L, 20L, 65, 10.0, 1.5, 3.2, false, now);
        repo.saveHouseStatus(status);

        assertTrue(fakeRedis.kvStore.containsKey("energy:telemetry:house:status:2"));
        assertEquals("2", fakeRedis.kvStore.get("energy:telemetry:user:house:20"));
        assertEquals(Optional.of(status), repo.findHouseStatusById(2L));
        assertEquals(Optional.of(status), repo.findHouseStatusByUserId(20L));
        assertEquals(1, repo.findAllHouseStatuses().size());

        ForecastResponse forecast = new ForecastResponse(
                45.7489, 21.2087, "Timisoara", now, 24,
                List.of(new ForecastPoint(now, 700.0, 0.34))
        );
        repo.cacheForecast(45.7489, 21.2087, forecast);
        assertEquals(Optional.of(forecast), repo.findCachedForecast(45.7489, 21.2087));

        repo.updateEvProximityStatus(2L, true);
        assertTrue(repo.isEvApproachingHome(2L));
        assertTrue(repo.findHouseStatusById(2L).orElseThrow().evApproachingHome());

        fakeRedis.simulateOutage = true;
        assertFalse(repo.isRedisReachable());
        assertTrue(repo.findHouseStatusById(2L).isPresent(), "Should serve from synchronized in-memory fallback during outage");
        assertTrue(repo.isEvApproachingHome(2L));
        assertEquals(1, repo.findAllHouseStatuses().size());
        assertEquals(Optional.of(forecast), repo.findCachedForecast(45.7489, 21.2087));
    }

    @Test
    void redisTimeSeriesSupportsRangeQueriesPruningAndOutageFallback() {
        FakeTelemetryRedisClient fakeRedis = new FakeTelemetryRedisClient();
        RedisTelemetryTimeSeriesRepository repo = new RedisTelemetryTimeSeriesRepository(
                fakeRedis, new TelemetryRedisKeys(), Duration.ofHours(2),
                new InMemoryTelemetryTimeSeriesRepository(Duration.ofHours(2), 500), true
        );

        Instant t0 = Instant.parse("2026-12-08T08:00:00Z");
        Instant t1 = t0.plus(Duration.ofHours(1));
        Instant t2 = t0.plus(Duration.ofHours(3));

        repo.appendSample(new PowerSample(1L, 1.0, 0.5, t0));
        repo.appendSample(new PowerSample(1L, 2.0, 3.0, t1));
        repo.appendSample(new PowerSample(1L, 2.5, 4.0, t2));

        List<PowerSample> samples = repo.findSamples(1L, t0, t2);
        assertEquals(2, samples.size(), "Sample at t0 should have been pruned by 2-hour retention window when t2 arrived");
        assertEquals(t1, samples.get(0).timestamp());
        assertEquals(t2, samples.get(1).timestamp());
        assertTrue(repo.findSamples(1L, t2, t1).isEmpty(), "Reversed time window must return empty list");

        fakeRedis.simulateOutage = true;
        List<PowerSample> fallbackSamples = repo.findSamples(1L, t0, t2);
        assertEquals(2, fallbackSamples.size(), "Outage must fall back seamlessly to in-memory time-series");
    }

    private static final class FakeTelemetryRedisClient implements TelemetryRedisClient {
        final Map<String, String> kvStore = new HashMap<>();
        final Map<String, Set<String>> setStore = new HashMap<>();
        final Map<String, NavigableMap<Double, Set<String>>> zsetStore = new HashMap<>();
        boolean simulateOutage = false;

        private void checkUp() {
            if (simulateOutage) {
                throw new RedisConnectionFailureException("Simulated Redis outage");
            }
        }

        @Override
        public boolean ping() {
            checkUp();
            return true;
        }

        @Override
        public String get(String key) {
            checkUp();
            return kvStore.get(key);
        }

        @Override
        public void set(String key, String value) {
            checkUp();
            kvStore.put(key, value);
        }

        @Override
        public void setWithTtl(String key, String value, Duration ttl) {
            checkUp();
            kvStore.put(key, value);
        }

        @Override
        public void setAdd(String key, String member) {
            checkUp();
            setStore.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(member);
        }

        @Override
        public Set<String> setMembers(String key) {
            checkUp();
            return setStore.getOrDefault(key, Set.of());
        }

        @Override
        public void zSetAdd(String key, String member, double score) {
            checkUp();
            zsetStore.computeIfAbsent(key, k -> new TreeMap<>())
                    .computeIfAbsent(score, s -> new LinkedHashSet<>())
                    .add(member);
        }

        @Override
        public Set<String> zSetRangeByScore(String key, double minScore, double maxScore) {
            checkUp();
            NavigableMap<Double, Set<String>> tree = zsetStore.get(key);
            if (tree == null) {
                return Set.of();
            }
            Set<String> out = new LinkedHashSet<>();
            tree.subMap(minScore, true, maxScore, true).values().forEach(out::addAll);
            return out;
        }

        @Override
        public void zSetRemoveRangeByScore(String key, double minScore, double maxScore) {
            checkUp();
            NavigableMap<Double, Set<String>> tree = zsetStore.get(key);
            if (tree != null) {
                tree.subMap(minScore, true, maxScore, true).clear();
            }
        }
    }
}

package EnergyCommunity.core.telemetry.client;

import EnergyCommunity.core.mcpServer.tools.model.HouseStatusReadResult;
import EnergyCommunity.core.telemetry.adapter.McpHouseStatusQueryAdapter;
import EnergyCommunity.core.telemetry.client.impl.CachingHouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.impl.CoreHouseMapper;
import EnergyCommunity.core.telemetry.client.impl.HttpHouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.impl.HttpTextTransport;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.service.HouseStatusService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class HouseConfigurationClientTest {

    @Test
    void coreHouseMapperAggregatesHardwareAndAppliesDefaultCoordinatesWhenNull() {
        String json = """
                {
                  "id": 7,
                  "name": "Villa Solar",
                  "latitude": null,
                  "longitude": null,
                  "currentConsumptionKw": 2.4,
                  "user": { "id": 15, "username": "ana" },
                  "batteries": [
                    { "id": 101, "capacityKwh": 10.0, "currentChargePercentage": 80.0, "maxPowerKw": 4.0, "status": "IDLE" },
                    { "id": 102, "capacityKwh": 5.0, "currentChargePercentage": 50.0, "maxPowerKw": 2.5, "status": "IDLE" }
                  ],
                  "solarPanels": [
                    { "id": 201, "maxCapacityKw": 4.0, "efficiency": 20.0, "orientation": "SOUTH" },
                    { "id": 202, "maxCapacityKw": 2.0, "efficiency": 20.0, "orientation": "EAST" }
                  ]
                }
                """;

        CoreHouseMapper mapper = new CoreHouseMapper();
        HouseSimulationProfile profile = mapper.parseSingleHouse(json).orElseThrow();
        HouseHardwareConfig hw = profile.hardware();

        assertEquals(7L, hw.houseId());
        assertEquals(15L, hw.userId());
        assertEquals("Villa Solar", hw.name());
        assertEquals(CoreHouseMapper.DEFAULT_LATITUDE, hw.latitude());
        assertEquals(CoreHouseMapper.DEFAULT_LONGITUDE, hw.longitude());
        assertEquals(15.0, hw.totalBatteryCapacityKwh(), 0.001);
        assertEquals(6.5, hw.maxBatteryPowerKw(), 0.001);
        assertEquals(6.0, hw.totalSolarCapacityKw(), 0.001);
        assertEquals(2, hw.solarPanelCount());
        assertEquals(2.4, hw.baselineConsumptionKw(), 0.001);
        assertEquals(101L, profile.primaryBatteryId());
        assertEquals(70.0, profile.initialChargePercentage(), 0.001);
        assertEquals(5.6, profile.effectiveSolarCapacityKw(), 0.001);
    }

    @Test
    void httpProviderQueriesCoreAndFallsBackToSingleDemoHouseOnlyWhenEnabled() {
        Map<String, String> responses = new HashMap<>();
        responses.put("http://core:8080/api/v1/houses", """
                [
                  {
                    "id": 3,
                    "name": "Core House",
                    "latitude": 45.75,
                    "longitude": 21.22,
                    "currentConsumptionKw": 1.6,
                    "user": { "id": 9 },
                    "batteries": [{ "id": 31, "capacityKwh": 13.5, "currentChargePercentage": 60, "maxPowerKw": 5.0 }],
                    "solarPanels": [{ "id": 41, "maxCapacityKw": 5.0, "efficiency": 20.0, "orientation": "SOUTH" }]
                  }
                ]
                """);
        responses.put("http://core:8080/api/v1/houses/3", """
                {
                  "id": 3,
                  "name": "Core House",
                  "latitude": 45.75,
                  "longitude": 21.22,
                  "currentConsumptionKw": 1.6,
                  "user": { "id": 9 },
                  "batteries": [{ "id": 31, "capacityKwh": 13.5, "currentChargePercentage": 60, "maxPowerKw": 5.0 }],
                  "solarPanels": [{ "id": 41, "maxCapacityKw": 5.0, "efficiency": 20.0, "orientation": "SOUTH" }]
                }
                """);
        responses.put("http://core:8080/api/v1/houses/user/9", responses.get("http://core:8080/api/v1/houses"));

        HttpTextTransport transport = url -> Optional.ofNullable(responses.get(url));
        HttpHouseConfigurationProvider provider = new HttpHouseConfigurationProvider(
                transport, new CoreHouseMapper(), "http://core:8080/", true
        );

        assertEquals(1, provider.getAllActiveHouseConfigurations().size());
        assertEquals("Core House", provider.getHouseConfiguration(3L).orElseThrow().name());
        assertEquals(3L, provider.getHouseConfigurationByUserId(9L).orElseThrow().houseId());

        HttpTextTransport offlineTransport = url -> Optional.empty();
        HttpHouseConfigurationProvider fallbackEnabled = new HttpHouseConfigurationProvider(
                offlineTransport, new CoreHouseMapper(), "http://core:8080", true
        );
        assertEquals(1, fallbackEnabled.getAllActiveHouseConfigurations().size());
        assertEquals(1L, fallbackEnabled.getHouseConfiguration(1L).orElseThrow().houseId());

        HttpHouseConfigurationProvider fallbackDisabled = new HttpHouseConfigurationProvider(
                offlineTransport, new CoreHouseMapper(), "http://core:8080", false
        );
        assertTrue(fallbackDisabled.getAllActiveHouseConfigurations().isEmpty());
        assertTrue(fallbackDisabled.getHouseConfiguration(1L).isEmpty());
    }

    @Test
    void cachingProviderServesFromCacheWithinTtlAndRefreshesAfterExpiration() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-08T10:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };

        AtomicInteger delegateCalls = new AtomicInteger();
        HouseConfigurationProvider delegate = new HouseConfigurationProvider() {
            @Override
            public Optional<HouseHardwareConfig> getHouseConfiguration(Long houseId) {
                return getAllActiveHouseConfigurations().stream()
                        .filter(h -> houseId.equals(h.houseId()))
                        .findFirst();
            }

            @Override
            public Optional<HouseHardwareConfig> getHouseConfigurationByUserId(Long userId) {
                return getAllActiveHouseConfigurations().stream()
                        .filter(h -> userId.equals(h.userId()))
                        .findFirst();
            }

            @Override
            public List<HouseHardwareConfig> getAllActiveHouseConfigurations() {
                int call = delegateCalls.incrementAndGet();
                return List.of(new HouseHardwareConfig(
                        1L, 10L, "House-v" + call, 45.75, 21.21, 13.5, 5.0, 6.5, 1, 1.5
                ));
            }
        };

        CachingHouseConfigurationProvider caching = new CachingHouseConfigurationProvider(
                delegate, Duration.ofSeconds(30), mutableClock
        );

        assertEquals("House-v1", caching.getAllActiveHouseConfigurations().getFirst().name());
        assertEquals("House-v1", caching.getHouseConfiguration(1L).orElseThrow().name());
        assertEquals(1, delegateCalls.get());

        now.set(now.get().plusSeconds(31));
        assertEquals("House-v2", caching.getAllActiveHouseConfigurations().getFirst().name());
        assertEquals(2, delegateCalls.get());
    }

    @Test
    void mcpHouseStatusAdapterPrefersExactHouseIdLookupBeforeUserFallback() {
        HouseHardwareConfig house1 = new HouseHardwareConfig(1L, 5L, "Primary", 45.10, 21.10, 10.0, 5.0, 4.0, 1, 1.2);
        HouseHardwareConfig house2 = new HouseHardwareConfig(2L, 5L, "GuestHouse", 46.20, 22.20, 15.0, 5.0, 6.0, 1, 1.8);

        HouseConfigurationProvider configProvider = new HouseConfigurationProvider() {
            @Override
            public Optional<HouseHardwareConfig> getHouseConfiguration(Long houseId) {
                if (Long.valueOf(1L).equals(houseId)) return Optional.of(house1);
                if (Long.valueOf(2L).equals(houseId)) return Optional.of(house2);
                return Optional.empty();
            }

            @Override
            public Optional<HouseHardwareConfig> getHouseConfigurationByUserId(Long userId) {
                return Optional.of(house1);
            }

            @Override
            public List<HouseHardwareConfig> getAllActiveHouseConfigurations() {
                return List.of(house1, house2);
            }
        };

        HouseStatusService statusService = new HouseStatusService() {
            @Override
            public Optional<HouseStatusResponse> getHouseStatus(Long houseId) {
                return Optional.empty();
            }

            @Override
            public Optional<HouseStatusResponse> getHouseStatusByUserId(Long userId) {
                return Optional.of(new HouseStatusResponse(
                        2L, 5L, 82, 15.0, 1.8, 3.1, false, Instant.parse("2026-12-08T12:00:00Z")
                ));
            }

            @Override
            public List<HouseStatusResponse> getAllHouseStatuses() {
                return List.of();
            }

            @Override
            public void setEvProximityStatus(Long houseId, boolean evApproachingHome) {
            }
        };

        McpHouseStatusQueryAdapter adapter = new McpHouseStatusQueryAdapter(statusService, configProvider);
        HouseStatusReadResult result = adapter.fetchHouseStatusByUserId("5").orElseThrow();

        assertEquals("2", result.houseId());
        assertEquals("GuestHouse", result.location().regionName());
        assertEquals(46.20, result.location().latitude(), 0.001);
        assertEquals(22.20, result.location().longitude(), 0.001);
    }
}

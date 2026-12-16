package EnergyCommunity.deployment;

import EnergyCommunity.core.telemetry.client.impl.HttpTextTransport;
import EnergyCommunity.core.telemetry.controller.DefaultTelemetryAPI;
import EnergyCommunity.core.telemetry.model.SimulationStatusResponse;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.impl.TelemetryRedisClient;
import EnergyCommunity.core.telemetry.service.ForecastService;
import EnergyCommunity.core.telemetry.service.HouseStatusService;
import EnergyCommunity.core.telemetry.service.TelemetryAggregationService;
import EnergyCommunity.core.telemetry.simulation.TelemetrySimulationService;
import EnergyCommunity.messageBroker.connection.MessageBrokerConnection;
import EnergyCommunity.messageBroker.producer.TelemetryEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TelemetryDeploymentAndContextTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void healthCheckerReportsUpDegradedAndDownBasedOnDependenciesAndFallbacks() {
        StubBrokerConnection broker = new StubBrokerConnection(true);
        StubRedisClient redis = new StubRedisClient(true);
        HttpTextTransport coreUp = url -> Optional.of("[]");
        StubSimulationService sim = new StubSimulationService(true);

        DependencyHealthChecker allUp = new DependencyHealthChecker(
                broker, redis, coreUp, sim, "http://localhost:8080", true, true, true, FIXED_CLOCK
        );
        TelemetryHealthReport upReport = allUp.checkHealth();
        assertEquals("UP", upReport.status());
        assertTrue(upReport.isReady());
        assertTrue(upReport.simulationRunning());
        assertEquals(3, upReport.dependencies().size());

        StubRedisClient redisDown = new StubRedisClient(false);
        DependencyHealthChecker degraded = new DependencyHealthChecker(
                broker, redisDown, coreUp, sim, "http://localhost:8080", true, true, true, FIXED_CLOCK
        );
        TelemetryHealthReport degradedReport = degraded.checkHealth();
        assertEquals("DEGRADED", degradedReport.status());
        assertTrue(degradedReport.isReady());

        DependencyHealthChecker hardDown = new DependencyHealthChecker(
                broker, redisDown, coreUp, sim, "http://localhost:8080", true, false, true, FIXED_CLOCK
        );
        TelemetryHealthReport downReport = hardDown.checkHealth();
        assertEquals("DOWN", downReport.status());
        assertFalse(downReport.isReady());
    }

    @Test
    void lifecycleOrchestratorCoordinatesStartupConnectAndShutdownCleanup() {
        StubBrokerConnection broker = new StubBrokerConnection(false);
        StubSimulationService sim = new StubSimulationService(true);
        DependencyHealthChecker checker = new DependencyHealthChecker(
                broker, new StubRedisClient(true), url -> Optional.of("[]"),
                sim, "http://localhost:8080", true, true, true, FIXED_CLOCK
        );

        TelemetryLifecycleOrchestrator orchestrator = new TelemetryLifecycleOrchestrator(checker, broker, sim);
        assertFalse(orchestrator.isRunning());

        orchestrator.start();
        assertTrue(orchestrator.isRunning());
        assertTrue(broker.isConnected());

        AtomicBoolean callbackRan = new AtomicBoolean(false);
        orchestrator.stop(() -> callbackRan.set(true));
        assertTrue(callbackRan.get());
        assertFalse(orchestrator.isRunning());
        assertFalse(sim.isRunning());
        assertFalse(broker.isConnected());
    }

    @Test
    void healthControllerReturns200WhenReadyAnd503WhenDown() throws Exception {
        DependencyHealthChecker readyChecker = new DependencyHealthChecker(
                new StubBrokerConnection(true), new StubRedisClient(false),
                url -> Optional.empty(), new StubSimulationService(false),
                "http://localhost:8080", true, true, true, FIXED_CLOCK
        );
        MockMvc readyMvc = MockMvcBuilders.standaloneSetup(new TelemetryHealthController(readyChecker)).build();

        readyMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.service").value("telemetry-service"));

        DependencyHealthChecker downChecker = new DependencyHealthChecker(
                new StubBrokerConnection(false), new StubRedisClient(false),
                url -> Optional.empty(), new StubSimulationService(false),
                "http://localhost:8080", false, false, false, FIXED_CLOCK
        );
        MockMvc downMvc = MockMvcBuilders.standaloneSetup(new TelemetryHealthController(downChecker)).build();

        downMvc.perform(get("/api/v1/telemetry/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"));
    }

    @Test
    void telemetryServerApplicationBootsIsolatedWithoutDataSourceAndShutsDownCleanly() {
        assertArrayEquals(new String[]{"telemetry"},
                TelemetryServerApplication.class.getAnnotation(Profile.class).value());
        assertArrayEquals(new String[]{"telemetry"},
                DefaultTelemetryAPI.class.getAnnotation(Profile.class).value());

        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(TelemetryServerApplication.class)
                .profiles("telemetry")
                .properties(
                        "server.port=0",
                        "energy.telemetry.simulation.auto-start=false",
                        "energy.broker.listener-auto-startup=false",
                        "energy.telemetry.core.base-url=http://127.0.0.1:19999",
                        "spring.data.redis.host=127.0.0.1",
                        "spring.data.redis.port=16379"
                )
                .run()) {
            assertTrue(ctx.getBeansOfType(DataSource.class).isEmpty(),
                    "Telemetry Service must never instantiate PostgreSQL DataSource (SSoT rule)");
            assertNotNull(ctx.getBean(DefaultTelemetryAPI.class));
            assertNotNull(ctx.getBean(TelemetryHealthController.class));
            assertNotNull(ctx.getBean(HouseStatusService.class));
            assertNotNull(ctx.getBean(ForecastService.class));
            assertNotNull(ctx.getBean(TelemetryAggregationService.class));
            assertNotNull(ctx.getBean(TelemetrySimulationService.class));
            assertNotNull(ctx.getBean(BatteryScheduleExecutionService.class));
            assertNotNull(ctx.getBean(TelemetryProjectionRepository.class));
            assertNotNull(ctx.getBean(MessageBrokerConnection.class));
            assertNotNull(ctx.getBean(TelemetryEventPublisher.class));
            assertTrue(ctx.getBean(TelemetryLifecycleOrchestrator.class).isRunning());
        }
    }

    private static final class StubBrokerConnection implements MessageBrokerConnection {
        private boolean connected;

        StubBrokerConnection(boolean connected) {
            this.connected = connected;
        }

        @Override public void connect() { connected = true; }
        @Override public void disconnect() { connected = false; }
        @Override public boolean isConnected() { return connected; }
        @Override public String getBrokerType() { return "RabbitMQ"; }
    }

    private static final class StubRedisClient implements TelemetryRedisClient {
        private final boolean reachable;

        StubRedisClient(boolean reachable) {
            this.reachable = reachable;
        }

        @Override public boolean ping() { return reachable; }
        @Override public String get(String key) { return null; }
        @Override public void set(String key, String value) {}
        @Override public void setWithTtl(String key, String value, Duration ttl) {}
        @Override public void setAdd(String key, String member) {}
        @Override public Set<String> setMembers(String key) { return Set.of(); }
        @Override public void zSetAdd(String key, String member, double score) {}
        @Override public Set<String> zSetRangeByScore(String key, double minScore, double maxScore) { return Set.of(); }
        @Override public void zSetRemoveRangeByScore(String key, double minScore, double maxScore) {}
    }

    private static final class StubSimulationService implements TelemetrySimulationService {
        private boolean running;

        StubSimulationService(boolean running) {
            this.running = running;
        }

        @Override public void startSimulation(int tickIntervalSeconds) { running = true; }
        @Override public void stopSimulation() { running = false; }
        @Override public boolean isRunning() { return running; }
        @Override public SimulationStatusResponse getStatus() {
            return new SimulationStatusResponse(running, 1, 5, Instant.now(FIXED_CLOCK));
        }
        @Override public void triggerSimulationTick() {}
        @Override public double calculateSimulatedSolarOutput(Long houseId, Instant atTime) { return 0.0; }
        @Override public double calculateSimulatedConsumption(Long houseId, Instant atTime) { return 1.5; }
    }
}

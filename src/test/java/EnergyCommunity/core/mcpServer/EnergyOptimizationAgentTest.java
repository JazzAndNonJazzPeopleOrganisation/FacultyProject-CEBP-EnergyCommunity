package EnergyCommunity.core.mcpServer;

import EnergyCommunity.core.mcpServer.agent.impl.DefaultAgentScheduler;
import EnergyCommunity.core.mcpServer.agent.impl.EnergyOptimizationAgent;
import EnergyCommunity.core.mcpServer.agent.impl.GeminiLlmClient;
import EnergyCommunity.core.mcpServer.agent.impl.HeuristicFallbackLlmClient;
import EnergyCommunity.core.mcpServer.agent.impl.ResilientLlmClient;
import EnergyCommunity.core.mcpServer.agent.model.LlmMessage;
import EnergyCommunity.core.mcpServer.agent.model.LlmResponse;
import EnergyCommunity.core.mcpServer.agent.model.OptimizationRunReport;
import EnergyCommunity.core.mcpServer.port.ForecastQueryPort;
import EnergyCommunity.core.mcpServer.port.HouseStatusQueryPort;
import EnergyCommunity.core.mcpServer.port.ProposalStoreContract;
import EnergyCommunity.core.mcpServer.port.impl.InMemoryProposalStore;
import EnergyCommunity.core.mcpServer.protocol.impl.DefaultMcpToolRegistry;
import EnergyCommunity.core.mcpServer.protocol.impl.RemoteHttpMcpServer;
import EnergyCommunity.core.mcpServer.protocol.impl.RemoteMcpClient;
import EnergyCommunity.core.mcpServer.tools.impl.GetForecastsTool;
import EnergyCommunity.core.mcpServer.tools.impl.GetHouseStatusTool;
import EnergyCommunity.core.mcpServer.tools.impl.ProposeBatteryScheduleTool;
import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.mcpServer.tools.model.ForecastPointData;
import EnergyCommunity.core.mcpServer.tools.model.ForecastReadResult;
import EnergyCommunity.core.mcpServer.tools.model.GeoLocationInput;
import EnergyCommunity.core.mcpServer.tools.model.HouseStatusReadResult;
import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.telemetry.factory.TelemetryFactory;
import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.model.ForecastResponse;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.service.ForecastService;
import EnergyCommunity.core.telemetry.service.HouseStatusService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class EnergyOptimizationAgentTest {

    private final Map<String, HouseStatusReadResult> sampleHouses = Map.of(
            "1", new HouseStatusReadResult("1", "101", new GeoLocationInput(45.7489, 21.2087, "Timisoara"),
                    82, 15.0, 1.4, 3.8, false, Instant.parse("2026-12-01T10:00:00Z")),
            "2", new HouseStatusReadResult("2", "102", new GeoLocationInput(45.7606, 21.2267, "Timisoara-North"),
                    68, 13.5, 2.1, 2.5, true, Instant.parse("2026-12-01T10:00:00Z")),
            "3", new HouseStatusReadResult("3", "103", new GeoLocationInput(45.7350, 21.1950, "Timisoara-South"),
                    22, 12.0, 1.9, 0.4, false, Instant.parse("2026-12-01T10:00:00Z"))
    );

    private final HouseStatusQueryPort sampleHousePort = new HouseStatusQueryPort() {
        @Override
        public Optional<HouseStatusReadResult> fetchHouseStatusByUserId(String userId) {
            return Optional.ofNullable(sampleHouses.get(userId));
        }

        @Override
        public List<String> listActiveUserIdsForOptimization() {
            return List.of("1", "2", "3");
        }
    };

    private final ForecastQueryPort sampleForecastPort = loc -> new ForecastReadResult(
            loc, Instant.parse("2026-12-01T10:00:00Z"), 24,
            List.of(
                    new ForecastPointData(Instant.parse("2026-12-02T03:00:00Z"), 0.0, 0.10),
                    new ForecastPointData(Instant.parse("2026-12-02T13:00:00Z"), 780.0, 0.16),
                    new ForecastPointData(Instant.parse("2026-12-02T19:00:00Z"), 0.0, 0.46)
            )
    );

    @Test
    void agentOptimizesAllThreeProfilesOverRemoteHttpMcpServer() {
        ProposalStoreContract store = new InMemoryProposalStore();
        DefaultMcpToolRegistry registry = new DefaultMcpToolRegistry();
        registry.registerTool(new GetHouseStatusTool(sampleHousePort));
        registry.registerTool(new GetForecastsTool(sampleForecastPort));
        registry.registerTool(new ProposeBatteryScheduleTool(store));

        RemoteHttpMcpServer server = new RemoteHttpMcpServer("127.0.0.1", 0, registry);
        server.start();
        try {
            RemoteMcpClient remoteClient = new RemoteMcpClient("http://127.0.0.1:" + server.getBoundPort() + "/mcp");
            remoteClient.start();

            EnergyOptimizationAgent agent = new EnergyOptimizationAgent(
                    remoteClient, new HeuristicFallbackLlmClient(), sampleHousePort);
            List<OptimizationRunReport> reports = agent.runNightlyCommunityOptimization();

            assertEquals(3, reports.size());
            assertEquals(BatteryActionType.SELL_TO_GRID, reports.get(0).generatedProposal().actionType());
            assertEquals(BatteryActionType.HOLD_FOR_EV, reports.get(1).generatedProposal().actionType());
            assertEquals(BatteryActionType.CHARGE_FROM_GRID, reports.get(2).generatedProposal().actionType());
            assertTrue(reports.stream().allMatch(r -> r.success()
                    && r.generatedProposal().status() == ProposalStatus.PENDING
                    && r.invokedTools().equals(List.of("get_house_status", "get_forecasts", "propose_battery_schedule"))));
            assertEquals(3, store.getAllProposals().size());
            remoteClient.stop();
        } finally {
            server.stop();
        }
    }

    @Test
    void resilientClientFallsBackAndSchedulerManagesLifecycle() {
        ProposalStoreContract store = new InMemoryProposalStore();
        DefaultMcpToolRegistry registry = new DefaultMcpToolRegistry();
        registry.registerTool(new GetHouseStatusTool(sampleHousePort));
        registry.registerTool(new GetForecastsTool(sampleForecastPort));
        registry.registerTool(new ProposeBatteryScheduleTool(store));

        RemoteHttpMcpServer server = new RemoteHttpMcpServer("127.0.0.1", 0, registry);
        ResilientLlmClient resilient = new ResilientLlmClient(
                (msgs, tools) -> { throw new IllegalStateException("HTTP 429 rate limit"); },
                new HeuristicFallbackLlmClient()
        );
        EnergyOptimizationAgent agent = new EnergyOptimizationAgent(server, resilient, sampleHousePort);
        DefaultAgentScheduler scheduler = new DefaultAgentScheduler(agent);

        assertFalse(scheduler.isSchedulerActive());
        scheduler.scheduleNightlyJob(LocalTime.of(20, 0));
        assertTrue(scheduler.isSchedulerActive());
        assertEquals(3, scheduler.triggerImmediateRun().size());
        scheduler.stopScheduler();
        assertFalse(scheduler.isSchedulerActive());
    }

    @Test
    void geminiClientParsesNativeFunctionCallResponse() throws Exception {
        HttpServer mockGemini = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockGemini.createContext("/models/", exchange -> {
            byte[] json = """
                    {"candidates":[{"content":{"parts":[{"functionCall":{"name":"get_house_status","args":{"user_id":"1"}}}]}}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, json.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(json);
            }
        });
        mockGemini.start();
        try {
            String baseUrl = "http://127.0.0.1:" + mockGemini.getAddress().getPort() + "/models/";
            GeminiLlmClient client = new GeminiLlmClient("test-key", "gemini-2.5-flash", baseUrl, HttpClient.newHttpClient());
            LlmResponse response = client.generateWithTools(List.of(LlmMessage.user("Optimize user_id=1")), List.of());

            assertTrue(response.hasToolCalls());
            assertEquals("get_house_status", response.toolCalls().get(0).toolName());
            assertEquals("1", response.toolCalls().get(0).arguments().get("user_id"));
        } finally {
            mockGemini.stop(0);
        }
    }

    @Test
    void integratesWithMember2TelemetryFactoryAdapters() {
        HouseStatusService stubStatus = new HouseStatusService() {
            private final HouseStatusResponse row = new HouseStatusResponse(501L, 77L, 88, 16.0, 1.5, 4.2, false, Instant.now());
            @Override public Optional<HouseStatusResponse> getHouseStatus(Long id) { return Optional.of(row); }
            @Override public Optional<HouseStatusResponse> getHouseStatusByUserId(Long id) { return Optional.of(row); }
            @Override public List<HouseStatusResponse> getAllHouseStatuses() { return List.of(row); }
            @Override public void setEvProximityStatus(Long id, boolean approaching) {}
        };
        ForecastService stubForecast = new ForecastService() {
            @Override public ForecastResponse get24HourForecast(Double lat, Double lon) {
                return new ForecastResponse(lat, lon, "Timisoara", Instant.now(), 24,
                        List.of(new ForecastPoint(Instant.parse("2026-12-02T19:00:00Z"), 0.0, 0.45)));
            }
            @Override public ForecastResponse get24HourForecastForHouse(Long id) { return get24HourForecast(45.74, 21.20); }
        };

        HouseStatusQueryPort m2House = TelemetryFactory.getInstance().createHouseStatusQueryPort(stubStatus);
        ForecastQueryPort m2Forecast = TelemetryFactory.getInstance().createForecastQueryPort(stubForecast);
        ProposalStoreContract store = new InMemoryProposalStore();

        DefaultMcpToolRegistry registry = new DefaultMcpToolRegistry();
        registry.registerTool(new GetHouseStatusTool(m2House));
        registry.registerTool(new GetForecastsTool(m2Forecast));
        registry.registerTool(new ProposeBatteryScheduleTool(store));

        RemoteHttpMcpServer server = new RemoteHttpMcpServer("127.0.0.1", 0, registry);
        EnergyOptimizationAgent agent = new EnergyOptimizationAgent(server, new HeuristicFallbackLlmClient(), m2House);
        OptimizationRunReport report = agent.optimizeEnergyForUser("77");

        assertTrue(report.success());
        assertEquals("77", report.generatedProposal().userId());
        assertEquals("501", report.generatedProposal().houseId());
        assertEquals(BatteryActionType.SELL_TO_GRID, report.generatedProposal().actionType());
    }
}

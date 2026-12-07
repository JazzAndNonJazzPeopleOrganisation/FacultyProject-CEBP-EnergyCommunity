package EnergyCommunity.core.mcpServer;

import EnergyCommunity.core.mcpServer.port.ProposalStoreContract;
import EnergyCommunity.core.mcpServer.port.impl.HttpForecastQueryAdapter;
import EnergyCommunity.core.mcpServer.port.impl.HttpHouseStatusQueryAdapter;
import EnergyCommunity.core.mcpServer.port.impl.HttpProposalSubmissionAdapter;
import EnergyCommunity.core.mcpServer.port.impl.InMemoryProposalStore;
import EnergyCommunity.core.mcpServer.tools.model.BatteryActionPlan;
import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.mcpServer.tools.model.BatteryProposal;
import EnergyCommunity.core.mcpServer.tools.model.ForecastReadResult;
import EnergyCommunity.core.mcpServer.tools.model.GeoLocationInput;
import EnergyCommunity.core.mcpServer.tools.model.HouseStatusReadResult;
import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.mcpServer.util.McpJsonMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class McpRuntimeAndHttpAdaptersTest {

    private HttpServer mockBackend;
    private String mockBaseUrl;

    @BeforeEach
    void setUp() throws Exception {
        mockBackend = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);

        mockBackend.createContext("/api/v1/telemetry/users/42/status", ex -> respond(ex, 200, """
                {"houseId":200,"userId":42,"batteryLevelPercent":79,"batteryCapacityKwh":14.0,
                 "currentConsumptionKw":1.6,"currentSolarProductionKw":3.4,"evApproachingHome":false,
                 "updatedAt":"2026-12-07T12:00:00Z"}"""));

        mockBackend.createContext("/api/v1/telemetry/houses/status", ex -> respond(ex, 200,
                "[{\"houseId\":200,\"userId\":42},{\"houseId\":201,\"userId\":43}]"));

        mockBackend.createContext("/api/v1/houses/user/42", ex -> respond(ex, 200,
                "[{\"id\":200,\"name\":\"Timisoara-West\",\"latitude\":45.7512,\"longitude\":21.2257}]"));

        mockBackend.createContext("/api/v1/telemetry/forecasts", ex -> respond(ex, 200, """
                {"latitude":45.7512,"longitude":21.2257,"regionName":"Timisoara-West",
                 "generatedAt":"2026-12-07T12:00:00Z","horizonHours":24,
                 "points":[{"time":"2026-12-08T13:00:00Z","solarRadiationWm2":760.5,"pricePerKwh":0.15},
                           {"time":"2026-12-08T19:00:00Z","solarRadiationWm2":0.0,"pricePerKwh":0.44}]}"""));

        mockBackend.createContext("/api/v1/proposals", ex -> respond(ex, 201,
                "{\"id\":\"core-prop-999\",\"houseId\":\"200\",\"status\":\"PENDING\",\"createdAt\":\"2026-12-07T12:05:00Z\"}"));

        mockBackend.start();
        mockBaseUrl = "http://127.0.0.1:" + mockBackend.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        mockBackend.stop(0);
    }

    @Test
    void httpAdaptersCommunicateWithTelemetryAndCoreRestEndpoints() {
        HttpHouseStatusQueryAdapter houseAdapter = new HttpHouseStatusQueryAdapter(mockBaseUrl, mockBaseUrl);
        Optional<HouseStatusReadResult> statusOpt = houseAdapter.fetchHouseStatusByUserId("42");
        assertTrue(statusOpt.isPresent());
        assertEquals(79, statusOpt.get().batteryLevelPercent());
        assertEquals("Timisoara-West", statusOpt.get().location().regionName());
        assertEquals(List.of("42", "43"), houseAdapter.listActiveUserIdsForOptimization());

        HttpForecastQueryAdapter forecastAdapter = new HttpForecastQueryAdapter(mockBaseUrl);
        ForecastReadResult forecast = forecastAdapter.fetchForecastForLocation(
                new GeoLocationInput(45.7512, 21.2257, "Timisoara-West"));
        assertEquals(2, forecast.points().size());
        assertEquals(0.44, forecast.points().get(1).pricePerKwh(), 0.01);

        ProposalStoreContract localStore = new InMemoryProposalStore();
        HttpProposalSubmissionAdapter proposalAdapter = new HttpProposalSubmissionAdapter(mockBaseUrl + "/api/v1/proposals", localStore);
        BatteryProposal created = proposalAdapter.submitProposal("42", new BatteryActionPlan(
                "200", BatteryActionType.SELL_TO_GRID, 40, Instant.parse("2026-12-08T19:00:00Z"),
                2.46, "Sell 40% at 19:00 UTC", "Peak evening price"));
        assertEquals("core-prop-999", created.id());
        assertEquals(ProposalStatus.PENDING, created.status());
    }

    @Test
    void factoryAssemblesStandaloneDemoRuntimeAndServesAgentHttpTrigger() throws Exception {
        McpServerFactory.McpRuntime runtime = McpServerFactory.createFromConfig(McpServerConfig.forLocalDemo(0));
        runtime.startAll(LocalTime.of(20, 0));
        try {
            String base = "http://127.0.0.1:" + runtime.server().getBoundPort();
            HttpClient client = HttpClient.newHttpClient();

            HttpResponse<String> runResp = client.send(
                    HttpRequest.newBuilder().uri(URI.create(base + "/api/mcp/agent/run"))
                            .POST(HttpRequest.BodyPublishers.ofString("{}")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, runResp.statusCode());
            JsonNode reports = McpJsonMapper.parseTree(runResp.body());
            assertEquals(3, reports.size());
            assertTrue(reports.get(0).path("success").asBoolean());

            HttpResponse<String> proposalsResp = client.send(
                    HttpRequest.newBuilder().uri(URI.create(base + "/api/mcp/proposals")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, proposalsResp.statusCode());
            assertEquals(3, McpJsonMapper.parseTree(proposalsResp.body()).size());
        } finally {
            runtime.stopAll();
        }
    }

    private void respond(com.sun.net.httpserver.HttpExchange ex, int code, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}

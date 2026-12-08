package EnergyCommunity.core.telemetry.controller;

import EnergyCommunity.core.telemetry.model.AggregatedMetricsResponse;
import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.model.ForecastResponse;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.model.SimulationStatusResponse;
import EnergyCommunity.core.telemetry.service.ForecastService;
import EnergyCommunity.core.telemetry.service.HouseNotFoundException;
import EnergyCommunity.core.telemetry.service.HouseStatusService;
import EnergyCommunity.core.telemetry.service.TelemetryAggregationService;
import EnergyCommunity.core.telemetry.simulation.TelemetrySimulationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DefaultTelemetryApiMockMvcTest {

    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

    private MockMvc mockMvc;
    private boolean simulationRunning;
    private int intervalSeconds = 5;

    @BeforeEach
    void setUp() {
        HouseStatusResponse house1 = new HouseStatusResponse(1L, 10L, 76, 13.5, 1.9, 4.2, false, NOW);

        HouseStatusService statusService = new HouseStatusService() {
            @Override
            public Optional<HouseStatusResponse> getHouseStatus(Long houseId) {
                return Long.valueOf(1L).equals(houseId) ? Optional.of(house1) : Optional.empty();
            }

            @Override
            public Optional<HouseStatusResponse> getHouseStatusByUserId(Long userId) {
                return Long.valueOf(10L).equals(userId) ? Optional.of(house1) : Optional.empty();
            }

            @Override
            public List<HouseStatusResponse> getAllHouseStatuses() {
                return List.of(house1);
            }

            @Override
            public void setEvProximityStatus(Long houseId, boolean evApproachingHome) {
                if (!Long.valueOf(1L).equals(houseId)) {
                    throw new HouseNotFoundException(houseId);
                }
            }
        };

        ForecastService forecastService = new ForecastService() {
            @Override
            public ForecastResponse get24HourForecast(Double latitude, Double longitude) {
                return new ForecastResponse(
                        latitude, longitude, "Timisoara", NOW, 24,
                        List.of(new ForecastPoint(NOW, 550.0, 0.16))
                );
            }

            @Override
            public ForecastResponse get24HourForecastForHouse(Long houseId) {
                return get24HourForecast(45.7489, 21.2087);
            }
        };

        TelemetryAggregationService aggregationService = new TelemetryAggregationService() {
            @Override
            public AggregatedMetricsResponse getAggregatedMetrics(Long houseId, Instant from, Instant to) {
                return getDailyMetrics(houseId);
            }

            @Override
            public AggregatedMetricsResponse getDailyMetrics(Long houseId) {
                if (!Long.valueOf(1L).equals(houseId)) {
                    throw new HouseNotFoundException(houseId);
                }
                return new AggregatedMetricsResponse(1L, 1.8, 3.2, 24.0, 30.0, 6.0, NOW.minusSeconds(86400), NOW);
            }
        };

        TelemetrySimulationService simulationService = new TelemetrySimulationService() {
            @Override public void startSimulation(int interval) {
                if (interval <= 0) throw new IllegalArgumentException("intervalSeconds must be > 0");
                simulationRunning = true;
                intervalSeconds = interval;
            }
            @Override public void stopSimulation() { simulationRunning = false; }
            @Override public boolean isRunning() { return simulationRunning; }
            @Override public SimulationStatusResponse getStatus() {
                return new SimulationStatusResponse(simulationRunning, 1, intervalSeconds, NOW);
            }
            @Override public void triggerSimulationTick() {}
            @Override public double calculateSimulatedSolarOutput(Long houseId, Instant atTime) { return 0; }
            @Override public double calculateSimulatedConsumption(Long houseId, Instant atTime) { return 0; }
        };

        DefaultTelemetryAPI controller = new DefaultTelemetryAPI(
                statusService, forecastService, aggregationService, simulationService
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new TelemetryExceptionHandler())
                .build();
    }

    @Test
    void houseStatusAndMetricsEndpointsReturnExpectedResponses() throws Exception {
        mockMvc.perform(get("/api/v1/telemetry/houses/1/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.houseId").value(1))
                .andExpect(jsonPath("$.userId").value(10))
                .andExpect(jsonPath("$.batteryLevelPercent").value(76));

        mockMvc.perform(get("/api/v1/telemetry/houses/999/status"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/telemetry/users/10/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.houseId").value(1));

        mockMvc.perform(get("/api/v1/telemetry/houses/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value(10));

        mockMvc.perform(get("/api/v1/telemetry/houses/1/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netEnergyBalanceKwh").value(6.0));

        mockMvc.perform(get("/api/v1/telemetry/houses/999/metrics"))
                .andExpect(status().isNotFound());
    }

    @Test
    void forecastProximityAndSimulationEndpointsValidateInputs() throws Exception {
        mockMvc.perform(get("/api/v1/telemetry/forecasts")
                        .param("latitude", "45.7489")
                        .param("longitude", "21.2087"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regionName").value("Timisoara"))
                .andExpect(jsonPath("$.horizonHours").value(24))
                .andExpect(jsonPath("$.points[0].solarRadiationWm2").value(550.0))
                .andExpect(jsonPath("$.points[0].pricePerKwh").value(0.16));

        mockMvc.perform(get("/api/v1/telemetry/forecasts")
                        .param("latitude", "91.0")
                        .param("longitude", "21.2087"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/telemetry/forecasts")
                        .param("latitude", "45.7489")
                        .param("longitude", "-181.0"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/telemetry/houses/1/proximity")
                        .param("approaching", "true"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/telemetry/houses/999/proximity")
                        .param("approaching", "true"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/telemetry/simulation/start")
                        .param("intervalSeconds", "0"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/telemetry/simulation/start")
                        .param("intervalSeconds", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.tickIntervalSeconds").value(5));

        mockMvc.perform(get("/api/v1/telemetry/simulation/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true));

        mockMvc.perform(post("/api/v1/telemetry/simulation/stop"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(false));
    }
}

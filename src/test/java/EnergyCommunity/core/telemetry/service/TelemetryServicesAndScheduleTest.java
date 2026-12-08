package EnergyCommunity.core.telemetry.service;

import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.model.BatteryStatus;
import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.config.TelemetryForecastProperties;
import EnergyCommunity.core.telemetry.model.AggregatedMetricsResponse;
import EnergyCommunity.core.telemetry.model.ForecastResponse;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.model.PowerSample;
import EnergyCommunity.core.telemetry.optimization.ActiveBatterySchedule;
import EnergyCommunity.core.telemetry.optimization.impl.DefaultBatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.provider.impl.DiurnalSolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.TimeOfUseEnergyTariffProvider;
import EnergyCommunity.core.telemetry.repository.impl.InMemoryTelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.impl.InMemoryTelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.service.impl.DefaultForecastService;
import EnergyCommunity.core.telemetry.service.impl.DefaultHouseStatusService;
import EnergyCommunity.core.telemetry.service.impl.DefaultTelemetryAggregationService;
import EnergyCommunity.messageBroker.consumer.ProjectionUpdatingTelemetryEventConsumer;
import EnergyCommunity.messageBroker.event.BatteryTelemetryEvent;
import EnergyCommunity.messageBroker.event.DynamicPriceEvent;
import EnergyCommunity.messageBroker.event.EvProximityEvent;
import EnergyCommunity.messageBroker.event.MeterReadingEvent;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import EnergyCommunity.messageBroker.event.SolarGenerationEvent;
import EnergyCommunity.messageBroker.producer.TelemetryEventPublisher;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TelemetryServicesAndScheduleTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-08T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void forecastServiceProduces24PointsCachesResultAndValidatesBounds() {
        InMemoryTelemetryProjectionRepository projectionRepo = new InMemoryTelemetryProjectionRepository(
                Duration.ofMinutes(15), FIXED_CLOCK
        );
        AtomicInteger solarCalls = new AtomicInteger();
        DiurnalSolarRadiationProvider countingSolar = new DiurnalSolarRadiationProvider() {
            @Override
            public List<EnergyCommunity.core.telemetry.model.ForecastPoint> getSolarRadiationForecast(
                    Double latitude, Double longitude, Instant fromTime, int horizonHours) {
                solarCalls.incrementAndGet();
                return super.getSolarRadiationForecast(latitude, longitude, fromTime, horizonHours);
            }
        };
        DefaultForecastService service = new DefaultForecastService(
                countingSolar,
                new TimeOfUseEnergyTariffProvider(new TelemetryForecastProperties(), FIXED_CLOCK),
                projectionRepo,
                singleHouseProvider(),
                new TelemetryForecastProperties(),
                FIXED_CLOCK
        );

        ForecastResponse first = service.get24HourForecast(45.7489, 21.2087);
        ForecastResponse second = service.get24HourForecast(45.7489, 21.2087);
        assertEquals(24, first.points().size());
        assertEquals(first, second);
        assertEquals(1, solarCalls.get(), "Second call must be served from cache");

        ForecastResponse houseForecast = service.get24HourForecastForHouse(1L);
        assertEquals("Casa 1", houseForecast.regionName());

        assertThrows(IllegalArgumentException.class, () -> service.get24HourForecast(95.0, 21.0));
        assertThrows(HouseNotFoundException.class, () -> service.get24HourForecastForHouse(999L));
    }

    @Test
    void aggregationServiceIntegratesPowerSamplesOverTimeWindow() {
        InMemoryTelemetryTimeSeriesRepository tsRepo = new InMemoryTelemetryTimeSeriesRepository();
        InMemoryTelemetryProjectionRepository projectionRepo = new InMemoryTelemetryProjectionRepository();

        Instant t0 = FIXED_NOW.minus(Duration.ofHours(2));
        Instant t1 = FIXED_NOW.minus(Duration.ofHours(1));
        tsRepo.appendSample(new PowerSample(1L, 2.0, 4.0, t0));
        tsRepo.appendSample(new PowerSample(1L, 4.0, 6.0, t1));

        DefaultTelemetryAggregationService aggregation = new DefaultTelemetryAggregationService(
                tsRepo, projectionRepo, singleHouseProvider(), FIXED_CLOCK
        );
        AggregatedMetricsResponse metrics = aggregation.getDailyMetrics(1L);

        assertEquals(3.0, metrics.averageConsumptionKw(), 0.001);
        assertEquals(4.0, metrics.peakConsumptionKw(), 0.001);
        assertEquals(6.0, metrics.totalConsumptionKwh(), 0.001);
        assertEquals(10.0, metrics.totalSolarProductionKwh(), 0.001);
        assertEquals(4.0, metrics.netEnergyBalanceKwh(), 0.001);

        assertThrows(HouseNotFoundException.class, () -> aggregation.getDailyMetrics(404L));
        assertThrows(IllegalArgumentException.class, () -> aggregation.getAggregatedMetrics(1L, FIXED_NOW, t0));
    }

    @Test
    void evProximityOverrideCancelsSellToGridAndPublishesOnlyTransitions() {
        InMemoryTelemetryProjectionRepository projectionRepo = new InMemoryTelemetryProjectionRepository(
                Duration.ofMinutes(15), FIXED_CLOCK
        );
        DefaultBatteryScheduleExecutionService scheduleService = new DefaultBatteryScheduleExecutionService(
                Duration.ofHours(2), FIXED_CLOCK
        );
        List<EvProximityEvent> publishedEvents = new ArrayList<>();
        TelemetryEventPublisher recordingPublisher = new RecordingPublisher(publishedEvents);

        DefaultHouseStatusService statusService = new DefaultHouseStatusService(
                projectionRepo, singleHouseProvider(), recordingPublisher, scheduleService, FIXED_CLOCK
        );

        List<HouseStatusResponse> all = statusService.getAllHouseStatuses();
        assertEquals(1, all.size());
        assertEquals(10L, all.getFirst().userId());

        scheduleService.registerAcceptedSchedule(new ProposalAcceptedEvent(
                "prop-sell", 1L, 10L, BatteryActionType.SELL_TO_GRID, 40, FIXED_NOW, 5.20, FIXED_NOW
        ));
        assertTrue(scheduleService.isGridExportAllowed(1L));

        statusService.setEvProximityStatus(1L, true);
        statusService.setEvProximityStatus(1L, true); // duplicate state should not emit second event

        assertEquals(1, publishedEvents.size());
        assertEquals(EvProximityEvent.ProximityType.APPROACHING_HOME, publishedEvents.getFirst().eventType());
        assertFalse(scheduleService.isGridExportAllowed(1L));
        ActiveBatterySchedule overridden = scheduleService.findActiveSchedule(1L, FIXED_NOW).orElseThrow();
        assertEquals(BatteryActionType.HOLD_FOR_EV, overridden.actionType());

        // New SELL_TO_GRID proposals must be rejected while EV is approaching
        scheduleService.registerAcceptedSchedule(new ProposalAcceptedEvent(
                "prop-sell-2", 1L, 10L, BatteryActionType.SELL_TO_GRID, 30, FIXED_NOW, 3.0, FIXED_NOW
        ));
        assertFalse(scheduleService.isGridExportAllowed(1L));

        statusService.setEvProximityStatus(1L, false);
        assertEquals(2, publishedEvents.size());
        assertEquals(EvProximityEvent.ProximityType.LEFT_HOME_AREA, publishedEvents.get(1).eventType());
        assertTrue(scheduleService.findActiveSchedule(1L, FIXED_NOW).isEmpty());

        assertThrows(HouseNotFoundException.class, () -> statusService.setEvProximityStatus(999L, true));
    }

    @Test
    void consumerUpdatesProjectionTimeSeriesPriceAndSchedules() {
        InMemoryTelemetryProjectionRepository projectionRepo = new InMemoryTelemetryProjectionRepository(
                Duration.ofMinutes(15), FIXED_CLOCK
        );
        InMemoryTelemetryTimeSeriesRepository tsRepo = new InMemoryTelemetryTimeSeriesRepository();
        DefaultBatteryScheduleExecutionService scheduleService = new DefaultBatteryScheduleExecutionService(
                Duration.ofHours(2), FIXED_CLOCK
        );
        ProjectionUpdatingTelemetryEventConsumer consumer = new ProjectionUpdatingTelemetryEventConsumer(
                projectionRepo, tsRepo, singleHouseProvider(), scheduleService, FIXED_CLOCK
        );

        consumer.onMeterReading(new MeterReadingEvent(1L, 2.2, FIXED_NOW));
        consumer.onSolarGeneration(new SolarGenerationEvent(1L, 4.8, FIXED_NOW));
        consumer.onBatteryTelemetry(new BatteryTelemetryEvent(1L, 50L, 84.4, 2.0, BatteryStatus.CHARGING, FIXED_NOW));
        consumer.onDynamicPrice(new DynamicPriceEvent(0.41, FIXED_NOW));
        consumer.onProposalAccepted(new ProposalAcceptedEvent(
                "p-1", 1L, 10L, BatteryActionType.CHARGE_FROM_SOLAR, 30, FIXED_NOW, 1.5, FIXED_NOW
        ));

        HouseStatusResponse status = projectionRepo.findHouseStatusById(1L).orElseThrow();
        assertEquals(2.2, status.currentConsumptionKw(), 0.001);
        assertEquals(4.8, status.currentSolarProductionKw(), 0.001);
        assertEquals(84, status.batteryLevelPercent());
        assertEquals(2, tsRepo.findSamples(1L, FIXED_NOW.minusSeconds(10), FIXED_NOW.plusSeconds(10)).size());
        assertEquals(0.41, consumer.getLatestDynamicPrice().orElseThrow().priceEurPerKwh(), 0.001);
        assertEquals(BatteryActionType.CHARGE_FROM_SOLAR,
                scheduleService.findActiveSchedule(1L, FIXED_NOW).orElseThrow().actionType());

        consumer.onEvProximity(new EvProximityEvent(1L, 10L, EvProximityEvent.ProximityType.APPROACHING_HOME, FIXED_NOW));
        assertTrue(projectionRepo.isEvApproachingHome(1L));
        assertFalse(scheduleService.isGridExportAllowed(1L));
    }

    private static HouseConfigurationProvider singleHouseProvider() {
        HouseHardwareConfig hw = new HouseHardwareConfig(
                1L, 10L, "Casa 1", 45.7489, 21.2087, 13.5, 5.0, 6.5, 1, 1.8
        );
        return new HouseConfigurationProvider() {
            @Override
            public Optional<HouseHardwareConfig> getHouseConfiguration(Long houseId) {
                return Long.valueOf(1L).equals(houseId) ? Optional.of(hw) : Optional.empty();
            }

            @Override
            public Optional<HouseHardwareConfig> getHouseConfigurationByUserId(Long userId) {
                return Long.valueOf(10L).equals(userId) ? Optional.of(hw) : Optional.empty();
            }

            @Override
            public List<HouseHardwareConfig> getAllActiveHouseConfigurations() {
                return List.of(hw);
            }
        };
    }

    private record RecordingPublisher(List<EvProximityEvent> evEvents) implements TelemetryEventPublisher {
        @Override public void publishMeterReading(MeterReadingEvent event) {}
        @Override public void publishSolarGeneration(SolarGenerationEvent event) {}
        @Override public void publishBatteryTelemetry(BatteryTelemetryEvent event) {}
        @Override public void publishDynamicPrice(DynamicPriceEvent event) {}
        @Override public void publishEvProximity(EvProximityEvent event) { evEvents.add(event); }
        @Override public void publishProposalAccepted(ProposalAcceptedEvent event) {}
    }
}

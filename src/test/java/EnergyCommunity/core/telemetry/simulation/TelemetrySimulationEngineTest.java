package EnergyCommunity.core.telemetry.simulation;

import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.model.BatteryStatus;
import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.HouseSimulationProfileProvider;
import EnergyCommunity.core.telemetry.config.TelemetryForecastProperties;
import EnergyCommunity.core.telemetry.config.TelemetrySimulationProperties;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.model.SimulationStatusResponse;
import EnergyCommunity.core.telemetry.optimization.ActiveBatterySchedule;
import EnergyCommunity.core.telemetry.optimization.impl.DefaultBatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.provider.impl.DiurnalSolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.TimeOfUseEnergyTariffProvider;
import EnergyCommunity.core.telemetry.repository.impl.InMemoryTelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.impl.InMemoryTelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.simulation.impl.BatteryStateModel;
import EnergyCommunity.core.telemetry.simulation.impl.DefaultTelemetrySimulationService;
import EnergyCommunity.core.telemetry.simulation.impl.HouseholdLoadModel;
import EnergyCommunity.core.telemetry.simulation.impl.SimulationTickPublisher;
import EnergyCommunity.core.telemetry.simulation.impl.SolarOutputModel;
import EnergyCommunity.messageBroker.consumer.ProjectionUpdatingTelemetryEventConsumer;
import EnergyCommunity.messageBroker.event.BatteryTelemetryEvent;
import EnergyCommunity.messageBroker.event.DynamicPriceEvent;
import EnergyCommunity.messageBroker.event.EvProximityEvent;
import EnergyCommunity.messageBroker.event.MeterReadingEvent;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import EnergyCommunity.messageBroker.event.SolarGenerationEvent;
import EnergyCommunity.messageBroker.producer.InMemoryTelemetryEventBus;
import EnergyCommunity.messageBroker.producer.TelemetryEventPublisher;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TelemetrySimulationEngineTest {

    private static final HouseSimulationProfile PROFILE = new HouseSimulationProfile(
            new HouseHardwareConfig(1L, 10L, "SimHouse", 45.7489, 21.2087, 10.0, 5.0, 6.0, 1, 1.5),
            100L,
            60.0,
            6.0
    );

    @Test
    void householdLoadAndSolarOutputFollowDiurnalPhysics() {
        HouseholdLoadModel loadModel = new HouseholdLoadModel();
        SolarOutputModel solarModel = new SolarOutputModel(new DiurnalSolarRadiationProvider(950.0));

        Instant night = Instant.parse("2026-06-21T23:00:00Z");
        Instant midday = Instant.parse("2026-06-21T10:30:00Z");
        Instant evening = Instant.parse("2026-06-21T19:30:00Z");

        double nightLoad = loadModel.computeLoadKw(PROFILE.hardware(), night);
        double eveningLoad = loadModel.computeLoadKw(PROFILE.hardware(), evening);
        assertTrue(nightLoad > 0.0 && eveningLoad > nightLoad);

        assertEquals(0.0, solarModel.computeSolarOutputKw(PROFILE, night));
        double middaySolar = solarModel.computeSolarOutputKw(PROFILE, midday);
        assertTrue(middaySolar > 3.5 && middaySolar <= 6.6);
    }

    @Test
    void batteryModelExecutesAllFiveActionTypesAndClampsSocBounds() {
        BatteryStateModel model = new BatteryStateModel();
        Instant now = Instant.parse("2026-12-08T12:00:00Z");

        // 1. SELL_TO_GRID discharges and lowers SoC
        BatteryStateModel.BatteryStepResult sell = model.stepBattery(
                PROFILE, 70.0, 1.0, 0.5, 1.0,
                Optional.of(new ActiveBatterySchedule("p1", 1L, BatteryActionType.SELL_TO_GRID, 40, now, now)),
                true, false
        );
        assertEquals(BatteryStatus.DISCHARGING, sell.status());
        assertEquals(-5.0, sell.powerKw(), 0.001);
        assertEquals(20.0, sell.nextSocPercent(), 0.001);

        // SELL_TO_GRID blocked when EV approaching -> HOLD_FOR_EV
        BatteryStateModel.BatteryStepResult blockedSell = model.stepBattery(
                PROFILE, 70.0, 1.0, 0.5, 1.0,
                Optional.of(new ActiveBatterySchedule("p1", 1L, BatteryActionType.SELL_TO_GRID, 40, now, now)),
                false, true
        );
        assertEquals(BatteryStatus.HOLD_FOR_EV, blockedSell.status());
        assertEquals(0.0, blockedSell.powerKw(), 0.001);
        assertEquals(70.0, blockedSell.nextSocPercent(), 0.001);

        // 2. CHARGE_FROM_SOLAR charges from surplus and clamps at 100%
        BatteryStateModel.BatteryStepResult chargeSolar = model.stepBattery(
                PROFILE, 90.0, 1.0, 5.0, 1.0,
                Optional.of(new ActiveBatterySchedule("p2", 1L, BatteryActionType.CHARGE_FROM_SOLAR, 50, now, now)),
                false, false
        );
        assertEquals(BatteryStatus.CHARGING, chargeSolar.status());
        assertEquals(4.0, chargeSolar.powerKw(), 0.001);
        assertEquals(100.0, chargeSolar.nextSocPercent(), 0.001);

        // 3. CHARGE_FROM_GRID charges at max power
        BatteryStateModel.BatteryStepResult chargeGrid = model.stepBattery(
                PROFILE, 30.0, 2.0, 0.0, 0.5,
                Optional.of(new ActiveBatterySchedule("p3", 1L, BatteryActionType.CHARGE_FROM_GRID, 80, now, now)),
                false, false
        );
        assertEquals(BatteryStatus.CHARGING, chargeGrid.status());
        assertEquals(5.0, chargeGrid.powerKw(), 0.001);
        assertEquals(55.0, chargeGrid.nextSocPercent(), 0.001);

        // 4. HOLD_FOR_EV preserves SoC
        BatteryStateModel.BatteryStepResult hold = model.stepBattery(
                PROFILE, 65.0, 3.0, 0.0, 1.0,
                Optional.of(new ActiveBatterySchedule("p4", 1L, BatteryActionType.HOLD_FOR_EV, 80, now, now)),
                false, false
        );
        assertEquals(BatteryStatus.HOLD_FOR_EV, hold.status());
        assertEquals(0.0, hold.powerKw(), 0.001);

        // 5. DISCHARGE_TO_HOME offsets household deficit
        BatteryStateModel.BatteryStepResult dischargeHome = model.stepBattery(
                PROFILE, 60.0, 3.5, 1.0, 1.0,
                Optional.of(new ActiveBatterySchedule("p5", 1L, BatteryActionType.DISCHARGE_TO_HOME, 40, now, now)),
                false, false
        );
        assertEquals(BatteryStatus.DISCHARGING, dischargeHome.status());
        assertEquals(-2.5, dischargeHome.powerKw(), 0.001);
        assertEquals(35.0, dischargeHome.nextSocPercent(), 0.001);
    }

    @Test
    void simulationServicePublishesTicksIntoBusAndManagesLifecycle() {
        Instant now = Instant.parse("2026-06-21T10:30:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);

        InMemoryTelemetryProjectionRepository projectionRepo = new InMemoryTelemetryProjectionRepository(
                Duration.ofMinutes(15), fixedClock
        );
        InMemoryTelemetryTimeSeriesRepository tsRepo = new InMemoryTelemetryTimeSeriesRepository();
        DefaultBatteryScheduleExecutionService scheduleService = new DefaultBatteryScheduleExecutionService(
                Duration.ofHours(2), fixedClock
        );

        StubProfileProvider configProvider = new StubProfileProvider();
        InMemoryTelemetryEventBus bus = new InMemoryTelemetryEventBus();
        ProjectionUpdatingTelemetryEventConsumer consumer = new ProjectionUpdatingTelemetryEventConsumer(
                projectionRepo, tsRepo, configProvider, scheduleService, fixedClock
        );
        bus.registerConsumer(consumer);

        TelemetryEventPublisher busPublisher = new TelemetryEventPublisher() {
            @Override public void publishMeterReading(MeterReadingEvent event) { bus.publishMeterReading(event); }
            @Override public void publishSolarGeneration(SolarGenerationEvent event) { bus.publishSolarGeneration(event); }
            @Override public void publishBatteryTelemetry(BatteryTelemetryEvent event) { bus.publishBatteryTelemetry(event); }
            @Override public void publishDynamicPrice(DynamicPriceEvent event) { bus.publishDynamicPrice(event); }
            @Override public void publishEvProximity(EvProximityEvent event) { bus.publishEvProximity(event); }
            @Override public void publishProposalAccepted(ProposalAcceptedEvent event) { bus.publishProposalAccepted(event); }
        };

        TelemetrySimulationProperties simProps = new TelemetrySimulationProperties();
        simProps.setAutoStart(false);
        simProps.setIntervalSeconds(5);

        DefaultTelemetrySimulationService simulator = new DefaultTelemetrySimulationService(
                configProvider,
                projectionRepo,
                scheduleService,
                scheduleService,
                new TimeOfUseEnergyTariffProvider(new TelemetryForecastProperties(), fixedClock),
                new HouseholdLoadModel(),
                new SolarOutputModel(new DiurnalSolarRadiationProvider()),
                new BatteryStateModel(),
                new SimulationTickPublisher(busPublisher),
                simProps,
                fixedClock
        );

        simulator.triggerSimulationTick();

        HouseStatusResponse snapshot = projectionRepo.findHouseStatusById(1L).orElseThrow();
        assertTrue(snapshot.currentConsumptionKw() > 0.0);
        assertTrue(snapshot.currentSolarProductionKw() > 0.0);
        assertTrue(consumer.getLatestDynamicPrice().isPresent());
        assertEquals(1, simulator.getStatus().simulatedHouseCount());
        assertEquals(now, simulator.getStatus().lastTickAt());

        assertThrows(IllegalArgumentException.class, () -> simulator.startSimulation(0));
        simulator.startSimulation(2);
        SimulationStatusResponse started = simulator.getStatus();
        assertTrue(started.running());
        assertEquals(2, started.tickIntervalSeconds());

        simulator.stopSimulation();
        assertFalse(simulator.isRunning());
        simulator.shutdown();
    }

    private static final class StubProfileProvider implements HouseConfigurationProvider, HouseSimulationProfileProvider {
        @Override public Optional<HouseHardwareConfig> getHouseConfiguration(Long houseId) {
            return Long.valueOf(1L).equals(houseId) ? Optional.of(PROFILE.hardware()) : Optional.empty();
        }
        @Override public Optional<HouseHardwareConfig> getHouseConfigurationByUserId(Long userId) {
            return Long.valueOf(10L).equals(userId) ? Optional.of(PROFILE.hardware()) : Optional.empty();
        }
        @Override public List<HouseHardwareConfig> getAllActiveHouseConfigurations() {
            return List.of(PROFILE.hardware());
        }
        @Override public Optional<HouseSimulationProfile> getSimulationProfile(Long houseId) {
            return Long.valueOf(1L).equals(houseId) ? Optional.of(PROFILE) : Optional.empty();
        }
        @Override public List<HouseSimulationProfile> getAllSimulationProfiles() {
            return List.of(PROFILE);
        }
    }
}

package EnergyCommunity.messageBroker.consumer;

import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.model.PowerSample;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.TelemetryTimeSeriesRepository;
import EnergyCommunity.messageBroker.event.BatteryTelemetryEvent;
import EnergyCommunity.messageBroker.event.DynamicPriceEvent;
import EnergyCommunity.messageBroker.event.EvProximityEvent;
import EnergyCommunity.messageBroker.event.MeterReadingEvent;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import EnergyCommunity.messageBroker.event.SolarGenerationEvent;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * {@link TelemetryEventConsumer} implementation that projects incoming broker events
 * into the secondary read store ({@link TelemetryProjectionRepository} and
 * {@link TelemetryTimeSeriesRepository}) and updates battery execution schedules.
 * <p>
 * Never writes to PostgreSQL, preserving Member 1's Core service as Single Source of Truth.
 */
public class ProjectionUpdatingTelemetryEventConsumer implements TelemetryEventConsumer {

    private static final int DEFAULT_BATTERY_PERCENT = 65;
    private static final double DEFAULT_BATTERY_CAPACITY_KWH = 13.5;

    private final TelemetryProjectionRepository projectionRepository;
    private final TelemetryTimeSeriesRepository timeSeriesRepository;
    private final HouseConfigurationProvider configProvider;
    private final BatteryScheduleExecutionService scheduleExecutionService;
    private final Clock clock;
    private final AtomicReference<DynamicPriceEvent> latestDynamicPrice = new AtomicReference<>();

    public ProjectionUpdatingTelemetryEventConsumer(
            TelemetryProjectionRepository projectionRepository,
            TelemetryTimeSeriesRepository timeSeriesRepository,
            HouseConfigurationProvider configProvider,
            BatteryScheduleExecutionService scheduleExecutionService,
            Clock clock) {
        this.projectionRepository = Objects.requireNonNull(projectionRepository, "projectionRepository must not be null");
        this.timeSeriesRepository = Objects.requireNonNull(timeSeriesRepository, "timeSeriesRepository must not be null");
        this.configProvider = configProvider;
        this.scheduleExecutionService = scheduleExecutionService;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public void onMeterReading(MeterReadingEvent event) {
        if (event == null || event.houseId() == null) {
            return;
        }
        Instant ts = resolveTimestamp(event.timestamp());
        double consumptionKw = Math.max(0.0, event.currentConsumptionKw());
        HouseStatusResponse current = resolveOrCreateSnapshot(event.houseId(), null, ts);
        HouseStatusResponse updated = new HouseStatusResponse(
                current.houseId(),
                current.userId(),
                current.batteryLevelPercent(),
                current.batteryCapacityKwh(),
                consumptionKw,
                current.currentSolarProductionKw(),
                current.evApproachingHome(),
                ts
        );
        projectionRepository.saveHouseStatus(updated);
        timeSeriesRepository.appendSample(new PowerSample(
                event.houseId(),
                consumptionKw,
                updated.currentSolarProductionKw(),
                ts
        ));
    }

    @Override
    public void onSolarGeneration(SolarGenerationEvent event) {
        if (event == null || event.houseId() == null) {
            return;
        }
        Instant ts = resolveTimestamp(event.timestamp());
        double solarKw = Math.max(0.0, event.solarProductionKw());
        HouseStatusResponse current = resolveOrCreateSnapshot(event.houseId(), null, ts);
        HouseStatusResponse updated = new HouseStatusResponse(
                current.houseId(),
                current.userId(),
                current.batteryLevelPercent(),
                current.batteryCapacityKwh(),
                current.currentConsumptionKw(),
                solarKw,
                current.evApproachingHome(),
                ts
        );
        projectionRepository.saveHouseStatus(updated);
        timeSeriesRepository.appendSample(new PowerSample(
                event.houseId(),
                updated.currentConsumptionKw(),
                solarKw,
                ts
        ));
    }

    @Override
    public void onBatteryTelemetry(BatteryTelemetryEvent event) {
        if (event == null || event.houseId() == null) {
            return;
        }
        Instant ts = resolveTimestamp(event.timestamp());
        int socPercent = clampPercent(event.currentChargePercentage());
        HouseStatusResponse current = resolveOrCreateSnapshot(event.houseId(), null, ts);
        HouseStatusResponse updated = new HouseStatusResponse(
                current.houseId(),
                current.userId(),
                socPercent,
                current.batteryCapacityKwh(),
                current.currentConsumptionKw(),
                current.currentSolarProductionKw(),
                current.evApproachingHome(),
                ts
        );
        projectionRepository.saveHouseStatus(updated);
    }

    @Override
    public void onDynamicPrice(DynamicPriceEvent event) {
        if (event != null) {
            latestDynamicPrice.set(event);
        }
    }

    @Override
    public void onEvProximity(EvProximityEvent event) {
        if (event == null || event.houseId() == null || event.eventType() == null) {
            return;
        }
        Instant ts = resolveTimestamp(event.timestamp());
        boolean approaching = event.eventType() == EvProximityEvent.ProximityType.APPROACHING_HOME;
        if (projectionRepository.findHouseStatusById(event.houseId()).isEmpty()) {
            HouseStatusResponse seeded = resolveOrCreateSnapshot(event.houseId(), event.userId(), ts);
            projectionRepository.saveHouseStatus(seeded);
        }
        projectionRepository.updateEvProximityStatus(event.houseId(), approaching);
        if (scheduleExecutionService != null) {
            scheduleExecutionService.applyEvProximityOverride(event.houseId(), approaching);
        }
    }

    @Override
    public void onProposalAccepted(ProposalAcceptedEvent event) {
        if (event == null || event.houseId() == null || scheduleExecutionService == null) {
            return;
        }
        scheduleExecutionService.registerAcceptedSchedule(event);
    }

    public Optional<DynamicPriceEvent> getLatestDynamicPrice() {
        return Optional.ofNullable(latestDynamicPrice.get());
    }

    private HouseStatusResponse resolveOrCreateSnapshot(Long houseId, Long fallbackUserId, Instant timestamp) {
        Optional<HouseStatusResponse> existing = projectionRepository.findHouseStatusById(houseId);
        if (existing.isPresent()) {
            return existing.get();
        }
        Optional<HouseHardwareConfig> cfgOpt = (configProvider != null)
                ? configProvider.getHouseConfiguration(houseId)
                : Optional.empty();

        Long userId = cfgOpt.map(HouseHardwareConfig::userId).orElse(fallbackUserId != null ? fallbackUserId : houseId);
        double capacityKwh = cfgOpt.map(HouseHardwareConfig::totalBatteryCapacityKwh).orElse(DEFAULT_BATTERY_CAPACITY_KWH);
        double baseConsumption = cfgOpt.map(HouseHardwareConfig::baselineConsumptionKw).orElse(0.0);
        boolean evApproaching = projectionRepository.isEvApproachingHome(houseId);

        return new HouseStatusResponse(
                houseId,
                userId,
                DEFAULT_BATTERY_PERCENT,
                capacityKwh,
                baseConsumption,
                0.0,
                evApproaching,
                timestamp
        );
    }

    private Instant resolveTimestamp(Instant candidate) {
        return candidate != null ? candidate : Instant.now(clock);
    }

    private static int clampPercent(double value) {
        return (int) Math.round(Math.max(0.0, Math.min(100.0, value)));
    }
}

package EnergyCommunity.core.telemetry.service.impl;

import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.HouseSimulationProfileProvider;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;
import EnergyCommunity.core.telemetry.model.HouseStatusResponse;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.service.HouseNotFoundException;
import EnergyCommunity.core.telemetry.service.HouseStatusService;
import EnergyCommunity.messageBroker.event.EvProximityEvent;
import EnergyCommunity.messageBroker.producer.TelemetryEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Default {@link HouseStatusService} backed by the secondary read projection,
 * lazily seeding initial household snapshots from Core configuration and publishing
 * EV proximity state transitions to the message broker.
 */
public class DefaultHouseStatusService implements HouseStatusService {

    private final TelemetryProjectionRepository projectionRepository;
    private final HouseConfigurationProvider configProvider;
    private final HouseSimulationProfileProvider profileProvider;
    private final TelemetryEventPublisher eventPublisher;
    private final BatteryScheduleExecutionService scheduleExecutionService;
    private final Clock clock;
    private final Set<Long> evOverrideInitializedHouses = ConcurrentHashMap.newKeySet();

    public DefaultHouseStatusService(
            TelemetryProjectionRepository projectionRepository,
            HouseConfigurationProvider configProvider,
            TelemetryEventPublisher eventPublisher,
            BatteryScheduleExecutionService scheduleExecutionService,
            Clock clock) {
        this.projectionRepository = Objects.requireNonNull(projectionRepository, "projectionRepository must not be null");
        this.configProvider = configProvider;
        this.profileProvider = (configProvider instanceof HouseSimulationProfileProvider p) ? p : null;
        this.eventPublisher = eventPublisher;
        this.scheduleExecutionService = scheduleExecutionService;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public Optional<HouseStatusResponse> getHouseStatus(Long houseId) {
        if (houseId == null) {
            return Optional.empty();
        }
        Optional<HouseStatusResponse> existing = projectionRepository.findHouseStatusById(houseId);
        if (existing.isPresent()) {
            return existing;
        }
        return seedSnapshotForHouse(houseId);
    }

    @Override
    public Optional<HouseStatusResponse> getHouseStatusByUserId(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Optional<HouseStatusResponse> existing = projectionRepository.findHouseStatusByUserId(userId);
        if (existing.isPresent()) {
            return existing;
        }
        if (configProvider == null) {
            return Optional.empty();
        }
        return configProvider.getHouseConfigurationByUserId(userId)
                .map(this::createAndSaveInitialSnapshot);
    }

    @Override
    public List<HouseStatusResponse> getAllHouseStatuses() {
        List<HouseStatusResponse> existing = projectionRepository.findAllHouseStatuses();
        if (!existing.isEmpty() || configProvider == null) {
            return existing;
        }
        List<HouseHardwareConfig> configs = configProvider.getAllActiveHouseConfigurations();
        for (HouseHardwareConfig cfg : configs) {
            if (cfg.houseId() != null && projectionRepository.findHouseStatusById(cfg.houseId()).isEmpty()) {
                createAndSaveInitialSnapshot(cfg);
            }
        }
        return projectionRepository.findAllHouseStatuses();
    }

    @Override
    public void setEvProximityStatus(Long houseId, boolean evApproachingHome) {
        if (houseId == null) {
            throw new HouseNotFoundException(null);
        }
        HouseStatusResponse snapshot = getHouseStatus(houseId)
                .orElseThrow(() -> new HouseNotFoundException(houseId));

        boolean previouslyInitialized = !evOverrideInitializedHouses.add(houseId);
        boolean previousState = projectionRepository.isEvApproachingHome(houseId);

        projectionRepository.updateEvProximityStatus(houseId, evApproachingHome);
        if (scheduleExecutionService != null) {
            scheduleExecutionService.applyEvProximityOverride(houseId, evApproachingHome);
        }

        if (eventPublisher != null && (!previouslyInitialized || previousState != evApproachingHome)) {
            EvProximityEvent.ProximityType type = evApproachingHome
                    ? EvProximityEvent.ProximityType.APPROACHING_HOME
                    : EvProximityEvent.ProximityType.LEFT_HOME_AREA;
            eventPublisher.publishEvProximity(new EvProximityEvent(
                    houseId,
                    snapshot.userId(),
                    type,
                    Instant.now(clock)
            ));
        }
    }

    private Optional<HouseStatusResponse> seedSnapshotForHouse(Long houseId) {
        if (configProvider == null) {
            return Optional.empty();
        }
        if (profileProvider != null) {
            return profileProvider.getSimulationProfile(houseId)
                    .map(this::createAndSaveInitialSnapshot);
        }
        return configProvider.getHouseConfiguration(houseId)
                .map(this::createAndSaveInitialSnapshot);
    }

    private HouseStatusResponse createAndSaveInitialSnapshot(HouseHardwareConfig cfg) {
        int initialSoc = (profileProvider != null)
                ? profileProvider.getSimulationProfile(cfg.houseId())
                        .map(p -> (int) Math.round(p.initialChargePercentage()))
                        .orElse(65)
                : 65;
        return saveInitialSnapshot(cfg, initialSoc);
    }

    private HouseStatusResponse createAndSaveInitialSnapshot(HouseSimulationProfile profile) {
        return saveInitialSnapshot(profile.hardware(), (int) Math.round(profile.initialChargePercentage()));
    }

    private HouseStatusResponse saveInitialSnapshot(HouseHardwareConfig cfg, int initialSocPercent) {
        HouseStatusResponse snapshot = new HouseStatusResponse(
                cfg.houseId(),
                cfg.userId(),
                Math.max(0, Math.min(100, initialSocPercent)),
                cfg.totalBatteryCapacityKwh(),
                cfg.baselineConsumptionKw(),
                0.0,
                projectionRepository.isEvApproachingHome(cfg.houseId()),
                Instant.now(clock)
        );
        projectionRepository.saveHouseStatus(snapshot);
        return snapshot;
    }
}

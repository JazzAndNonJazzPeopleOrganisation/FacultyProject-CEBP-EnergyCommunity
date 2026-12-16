package EnergyCommunity.core.telemetry.simulation.impl;

import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.HouseSimulationProfileProvider;
import EnergyCommunity.core.telemetry.config.TelemetrySimulationProperties;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;
import EnergyCommunity.core.telemetry.model.SimulationStatusResponse;
import EnergyCommunity.core.telemetry.optimization.ActiveBatterySchedule;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleLookup;
import EnergyCommunity.core.telemetry.provider.EnergyTariffProvider;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.simulation.TelemetrySimulationService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Modular background telemetry simulation engine computing diurnal household load,
 * irradiance-driven solar generation, schedule-aware battery SoC steps, and market price ticks.
 */
public class DefaultTelemetrySimulationService implements TelemetrySimulationService {

    private static final Logger log = LoggerFactory.getLogger(DefaultTelemetrySimulationService.class);
    private static final double SECONDS_PER_HOUR = 3600.0;

    private final HouseConfigurationProvider configProvider;
    private final HouseSimulationProfileProvider profileProvider;
    private final TelemetryProjectionRepository projectionRepository;
    private final BatteryScheduleExecutionService scheduleExecutionService;
    private final BatteryScheduleLookup scheduleLookup;
    private final EnergyTariffProvider tariffProvider;
    private final HouseholdLoadModel loadModel;
    private final SolarOutputModel solarModel;
    private final BatteryStateModel batteryModel;
    private final SimulationTickPublisher tickPublisher;
    private final TelemetrySimulationProperties properties;
    private final Clock clock;

    private final Map<Long, Double> batterySocByHouse = new ConcurrentHashMap<>();
    private final AtomicReference<List<HouseSimulationProfile>> cachedProfiles = new AtomicReference<>(List.of());
    private final AtomicReference<Instant> lastHouseRefresh = new AtomicReference<>(Instant.EPOCH);
    private final AtomicReference<Instant> lastTickAt = new AtomicReference<>();
    private final AtomicInteger simulatedHouseCount = new AtomicInteger(0);

    private volatile boolean running = false;
    private volatile int tickIntervalSeconds;
    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> scheduledFuture;

    public DefaultTelemetrySimulationService(
            HouseConfigurationProvider configProvider,
            TelemetryProjectionRepository projectionRepository,
            BatteryScheduleExecutionService scheduleExecutionService,
            BatteryScheduleLookup scheduleLookup,
            EnergyTariffProvider tariffProvider,
            HouseholdLoadModel loadModel,
            SolarOutputModel solarModel,
            BatteryStateModel batteryModel,
            SimulationTickPublisher tickPublisher,
            TelemetrySimulationProperties properties,
            Clock clock) {
        this.configProvider = configProvider;
        this.profileProvider = (configProvider instanceof HouseSimulationProfileProvider p) ? p : null;
        this.projectionRepository = projectionRepository;
        this.scheduleExecutionService = scheduleExecutionService;
        this.scheduleLookup = scheduleLookup;
        this.tariffProvider = Objects.requireNonNull(tariffProvider, "tariffProvider must not be null");
        this.loadModel = Objects.requireNonNull(loadModel, "loadModel must not be null");
        this.solarModel = Objects.requireNonNull(solarModel, "solarModel must not be null");
        this.batteryModel = Objects.requireNonNull(batteryModel, "batteryModel must not be null");
        this.tickPublisher = Objects.requireNonNull(tickPublisher, "tickPublisher must not be null");
        this.properties = (properties != null) ? properties : new TelemetrySimulationProperties();
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.tickIntervalSeconds = this.properties.getIntervalSeconds();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        if (properties.isAutoStart()) {
            log.info("Auto-starting telemetry simulation loop (interval={}s).", properties.getIntervalSeconds());
            startSimulation(properties.getIntervalSeconds());
        }
    }

    @Override
    public synchronized void startSimulation(int tickIntervalSeconds) {
        if (tickIntervalSeconds <= 0) {
            throw new IllegalArgumentException("tickIntervalSeconds must be greater than 0");
        }
        cancelScheduledTask();
        ensureScheduler();
        this.tickIntervalSeconds = tickIntervalSeconds;
        this.running = true;
        this.scheduledFuture = scheduler.scheduleAtFixedRate(
                this::safeTriggerTick,
                0L,
                tickIntervalSeconds,
                TimeUnit.SECONDS
        );
    }

    @Override
    public synchronized void stopSimulation() {
        this.running = false;
        cancelScheduledTask();
    }

    @PreDestroy
    public synchronized void shutdown() {
        stopSimulation();
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public SimulationStatusResponse getStatus() {
        return new SimulationStatusResponse(
                running,
                simulatedHouseCount.get(),
                tickIntervalSeconds,
                lastTickAt.get()
        );
    }

    @Override
    public void triggerSimulationTick() {
        Instant now = Instant.now(clock);
        List<HouseSimulationProfile> profiles = getOrRefreshProfiles(now);
        double deltaHours = Math.max(1, tickIntervalSeconds) / SECONDS_PER_HOUR;

        for (HouseSimulationProfile profile : profiles) {
            simulateSingleHouse(profile, now, deltaHours);
        }
        tickPublisher.publishMarketPrice(tariffProvider.getCurrentTariff(), now);
        simulatedHouseCount.set(profiles.size());
        lastTickAt.set(now);
    }

    @Override
    public double calculateSimulatedSolarOutput(Long houseId, Instant atTime) {
        Instant target = (atTime != null) ? atTime : Instant.now(clock);
        return findProfile(houseId)
                .map(profile -> solarModel.computeSolarOutputKw(profile, target))
                .orElse(0.0);
    }

    @Override
    public double calculateSimulatedConsumption(Long houseId, Instant atTime) {
        Instant target = (atTime != null) ? atTime : Instant.now(clock);
        return findProfile(houseId)
                .map(profile -> loadModel.computeLoadKw(profile.hardware(), target))
                .orElse(0.0);
    }

    private void simulateSingleHouse(HouseSimulationProfile profile, Instant now, double deltaHours) {
        HouseHardwareConfig hw = profile.hardware();
        if (hw == null || hw.houseId() == null) {
            return;
        }
        Long houseId = hw.houseId();
        double currentSoc = resolveInitialSoc(profile);
        double loadKw = loadModel.computeLoadKw(hw, now);
        double solarKw = solarModel.computeSolarOutputKw(profile, now);

        boolean evApproaching = projectionRepository != null && projectionRepository.isEvApproachingHome(houseId);
        Optional<ActiveBatterySchedule> activeSchedule = (scheduleLookup != null)
                ? scheduleLookup.findActiveSchedule(houseId, now)
                : Optional.empty();
        boolean exportAllowed = scheduleExecutionService != null && scheduleExecutionService.isGridExportAllowed(houseId);

        BatteryStateModel.BatteryStepResult batteryResult = batteryModel.stepBattery(
                profile,
                currentSoc,
                loadKw,
                solarKw,
                deltaHours,
                activeSchedule,
                exportAllowed,
                evApproaching
        );
        batterySocByHouse.put(houseId, batteryResult.nextSocPercent());

        Long batteryId = (profile.primaryBatteryId() != null) ? profile.primaryBatteryId() : houseId;
        tickPublisher.publishHouseTick(houseId, batteryId, loadKw, solarKw, batteryResult, now);
    }

    private double resolveInitialSoc(HouseSimulationProfile profile) {
        Long houseId = profile.hardware().houseId();
        return batterySocByHouse.computeIfAbsent(houseId, id -> {
            if (projectionRepository != null) {
                Optional<Integer> existingSoc = projectionRepository.findHouseStatusById(id)
                        .map(s -> s.batteryLevelPercent());
                if (existingSoc.isPresent()) {
                    return existingSoc.get().doubleValue();
                }
            }
            return profile.initialChargePercentage();
        });
    }

    private List<HouseSimulationProfile> getOrRefreshProfiles(Instant now) {
        List<HouseSimulationProfile> current = cachedProfiles.get();
        Duration age = Duration.between(lastHouseRefresh.get(), now);
        if (!current.isEmpty() && age.compareTo(properties.getHouseRefreshInterval()) < 0) {
            return current;
        }
        List<HouseSimulationProfile> refreshed = loadProfilesFromProvider();
        cachedProfiles.set(refreshed);
        lastHouseRefresh.set(now);
        return refreshed;
    }

    private List<HouseSimulationProfile> loadProfilesFromProvider() {
        if (profileProvider != null) {
            List<HouseSimulationProfile> list = profileProvider.getAllSimulationProfiles();
            return (list != null) ? list : List.of();
        }
        if (configProvider != null) {
            List<HouseHardwareConfig> configs = configProvider.getAllActiveHouseConfigurations();
            if (configs == null) {
                return List.of();
            }
            return configs.stream()
                    .map(DefaultTelemetrySimulationService::toDefaultProfile)
                    .toList();
        }
        return List.of();
    }

    private Optional<HouseSimulationProfile> findProfile(Long houseId) {
        if (houseId == null) {
            return Optional.empty();
        }
        Optional<HouseSimulationProfile> inCache = cachedProfiles.get().stream()
                .filter(p -> p.hardware() != null && houseId.equals(p.hardware().houseId()))
                .findFirst();
        if (inCache.isPresent()) {
            return inCache;
        }
        if (profileProvider != null) {
            return profileProvider.getSimulationProfile(houseId);
        }
        if (configProvider != null) {
            return configProvider.getHouseConfiguration(houseId)
                    .map(DefaultTelemetrySimulationService::toDefaultProfile);
        }
        return Optional.empty();
    }

    private static HouseSimulationProfile toDefaultProfile(HouseHardwareConfig hw) {
        return new HouseSimulationProfile(hw, hw.houseId(), 65.0, hw.totalSolarCapacityKw());
    }

    private void safeTriggerTick() {
        try {
            triggerSimulationTick();
        } catch (RuntimeException ex) {
            log.warn("Telemetry simulation tick encountered an error: {}", ex.getMessage());
        }
    }

    private void ensureScheduler() {
        if (scheduler == null || scheduler.isShutdown()) {
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "telemetry-simulator");
                t.setDaemon(true);
                return t;
            });
        }
    }

    private void cancelScheduledTask() {
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
            scheduledFuture = null;
        }
    }
}

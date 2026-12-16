package EnergyCommunity.core.telemetry.optimization.impl;

import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.telemetry.optimization.ActiveBatterySchedule;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleLookup;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe implementation of {@link BatteryScheduleExecutionService} and
 * {@link BatteryScheduleLookup}. Manages approved AI schedules and enforces
 * immediate outbound grid-export suspension when an EV approaches home.
 */
public class DefaultBatteryScheduleExecutionService implements BatteryScheduleExecutionService, BatteryScheduleLookup {

    private static final Logger log = LoggerFactory.getLogger(DefaultBatteryScheduleExecutionService.class);
    private static final Duration DEFAULT_EXECUTION_WINDOW = Duration.ofHours(2);
    private static final String EV_OVERRIDE_PREFIX = "ev-override-";

    private final Map<Long, ActiveBatterySchedule> schedulesByHouse = new ConcurrentHashMap<>();
    private final Map<Long, Boolean> evApproachingByHouse = new ConcurrentHashMap<>();
    private final Duration executionWindow;
    private final Clock clock;

    public DefaultBatteryScheduleExecutionService() {
        this(DEFAULT_EXECUTION_WINDOW, Clock.systemUTC());
    }

    public DefaultBatteryScheduleExecutionService(Duration executionWindow, Clock clock) {
        this.executionWindow = (executionWindow != null && !executionWindow.isNegative() && !executionWindow.isZero())
                ? executionWindow
                : DEFAULT_EXECUTION_WINDOW;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public void registerAcceptedSchedule(ProposalAcceptedEvent event) {
        if (event == null || event.houseId() == null || event.actionType() == null) {
            return;
        }
        Long houseId = event.houseId();
        boolean evApproaching = Boolean.TRUE.equals(evApproachingByHouse.get(houseId));
        if (evApproaching && event.actionType() == BatteryActionType.SELL_TO_GRID) {
            log.info("Ignored SELL_TO_GRID proposal {} for house {} because EV is approaching home.",
                    event.proposalId(), houseId);
            return;
        }

        ActiveBatterySchedule schedule = new ActiveBatterySchedule(
                event.proposalId(),
                houseId,
                event.actionType(),
                clampPercentage(event.batteryPercentage()),
                event.executeAt(),
                Instant.now(clock)
        );
        schedulesByHouse.put(houseId, schedule);
        log.info("Registered accepted battery schedule {} ({}) for house {} at {}.",
                schedule.proposalId(), schedule.actionType(), houseId, schedule.executeAt());
    }

    @Override
    public void applyEvProximityOverride(Long houseId, boolean approachingHome) {
        if (houseId == null) {
            return;
        }
        evApproachingByHouse.put(houseId, approachingHome);
        if (approachingHome) {
            enforceEvHold(houseId);
        } else {
            clearSyntheticEvOverride(houseId);
        }
    }

    @Override
    public boolean isGridExportAllowed(Long houseId) {
        if (houseId == null || Boolean.TRUE.equals(evApproachingByHouse.get(houseId))) {
            return false;
        }
        return findActiveSchedule(houseId, Instant.now(clock))
                .map(schedule -> schedule.actionType() == BatteryActionType.SELL_TO_GRID)
                .orElse(false);
    }

    @Override
    public void cancelActiveSchedule(Long houseId) {
        if (houseId != null) {
            schedulesByHouse.remove(houseId);
        }
    }

    @Override
    public Optional<ActiveBatterySchedule> findActiveSchedule(Long houseId, Instant atTime) {
        if (houseId == null || atTime == null) {
            return Optional.empty();
        }
        if (Boolean.TRUE.equals(evApproachingByHouse.get(houseId))) {
            return Optional.of(evHoldSchedule(houseId, atTime));
        }
        ActiveBatterySchedule schedule = schedulesByHouse.get(houseId);
        if (schedule == null) {
            return Optional.empty();
        }
        return schedule.isActiveAt(atTime, executionWindow) ? Optional.of(schedule) : Optional.empty();
    }

    private void enforceEvHold(Long houseId) {
        ActiveBatterySchedule existing = schedulesByHouse.get(houseId);
        if (existing != null && existing.actionType() == BatteryActionType.SELL_TO_GRID) {
            log.info("EV approaching house {}; cancelling active SELL_TO_GRID schedule {}.",
                    houseId, existing.proposalId());
        }
        schedulesByHouse.put(houseId, evHoldSchedule(houseId, Instant.now(clock)));
    }

    private void clearSyntheticEvOverride(Long houseId) {
        schedulesByHouse.computeIfPresent(houseId, (id, existing) ->
                existing.proposalId() != null && existing.proposalId().startsWith(EV_OVERRIDE_PREFIX)
                        ? null
                        : existing
        );
    }

    private static ActiveBatterySchedule evHoldSchedule(Long houseId, Instant now) {
        return new ActiveBatterySchedule(
                EV_OVERRIDE_PREFIX + houseId,
                houseId,
                BatteryActionType.HOLD_FOR_EV,
                80,
                null,
                now
        );
    }

    private static int clampPercentage(int pct) {
        return Math.max(0, Math.min(100, pct));
    }
}

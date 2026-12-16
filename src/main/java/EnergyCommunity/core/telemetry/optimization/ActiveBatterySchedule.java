package EnergyCommunity.core.telemetry.optimization;

import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;

import java.time.Duration;
import java.time.Instant;

/**
 * Runtime representation of an accepted or EV-override battery operational schedule.
 *
 * @param proposalId        Source proposal ID (or synthetic EV-override identifier)
 * @param houseId           Target house identifier
 * @param actionType        Scheduled battery operation type
 * @param batteryPercentage Target percentage allocation (0 - 100)
 * @param executeAt         Scheduled start timestamp (null means immediate)
 * @param registeredAt      Timestamp when this schedule entered the execution engine
 */
public record ActiveBatterySchedule(
        String proposalId,
        Long houseId,
        BatteryActionType actionType,
        int batteryPercentage,
        Instant executeAt,
        Instant registeredAt
) {
    public boolean isActiveAt(Instant now, Duration executionWindow) {
        if (now == null) {
            return false;
        }
        if (executeAt == null) {
            return true;
        }
        Duration effectiveWindow = (executionWindow != null && !executionWindow.isNegative() && !executionWindow.isZero())
                ? executionWindow
                : Duration.ofHours(2);
        return !now.isBefore(executeAt) && now.isBefore(executeAt.plus(effectiveWindow));
    }
}

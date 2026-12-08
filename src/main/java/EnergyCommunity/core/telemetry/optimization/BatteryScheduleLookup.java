package EnergyCommunity.core.telemetry.optimization;

import java.time.Instant;
import java.util.Optional;

/**
 * Read capability exposing the active battery operational schedule for a house
 * so simulation and control loops can execute all five {@code BatteryActionType}s.
 */
public interface BatteryScheduleLookup {

    Optional<ActiveBatterySchedule> findActiveSchedule(Long houseId, Instant atTime);
}

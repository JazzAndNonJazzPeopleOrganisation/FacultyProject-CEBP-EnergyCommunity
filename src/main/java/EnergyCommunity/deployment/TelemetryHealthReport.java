package EnergyCommunity.deployment;

import java.time.Instant;
import java.util.List;

/**
 * Aggregated runtime readiness and dependency health report for the Telemetry Service.
 */
public record TelemetryHealthReport(
        String status,
        String service,
        Instant checkedAt,
        boolean simulationRunning,
        List<DependencyStatus> dependencies
) {
    public boolean isReady() {
        return !"DOWN".equals(status);
    }
}

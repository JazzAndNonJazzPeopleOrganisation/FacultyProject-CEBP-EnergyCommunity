package EnergyCommunity.deployment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

/**
 * Runtime readiness and dependency health endpoint for the standalone Telemetry Service.
 */
@RestController
@Profile("telemetry")
@Tag(name = "Telemetry Health API", description = "Startup readiness and dependency health probes for Telemetry Service")
public class TelemetryHealthController {

    private final DependencyHealthChecker healthChecker;

    public TelemetryHealthController(DependencyHealthChecker healthChecker) {
        this.healthChecker = Objects.requireNonNull(healthChecker, "healthChecker must not be null");
    }

    @Operation(summary = "Check telemetry service health", description = "Reports RabbitMQ broker, Redis read store, Core Energy Service, and simulation status")
    @GetMapping({"/api/v1/telemetry/health", "/health"})
    public ResponseEntity<TelemetryHealthReport> health() {
        TelemetryHealthReport report = healthChecker.checkHealth();
        HttpStatus status = report.isReady() ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(report);
    }
}

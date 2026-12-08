package EnergyCommunity.deployment;

import EnergyCommunity.core.telemetry.client.impl.HttpTextTransport;
import EnergyCommunity.core.telemetry.repository.impl.TelemetryRedisClient;
import EnergyCommunity.core.telemetry.simulation.TelemetrySimulationService;
import EnergyCommunity.messageBroker.connection.MessageBrokerConnection;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Evaluates downstream infrastructure dependencies (message broker, Redis read store,
 * and Core Energy Service) for startup readiness and runtime health checks.
 */
public class DependencyHealthChecker {

    private static final String SERVICE_NAME = "telemetry-service";

    private final MessageBrokerConnection brokerConnection;
    private final TelemetryRedisClient redisClient;
    private final HttpTextTransport httpTransport;
    private final TelemetrySimulationService simulationService;
    private final String coreBaseUrl;
    private final boolean brokerFallbackEnabled;
    private final boolean redisFallbackEnabled;
    private final boolean coreDemoFallbackEnabled;
    private final Clock clock;

    public DependencyHealthChecker(
            MessageBrokerConnection brokerConnection,
            TelemetryRedisClient redisClient,
            HttpTextTransport httpTransport,
            TelemetrySimulationService simulationService,
            String coreBaseUrl,
            boolean brokerFallbackEnabled,
            boolean redisFallbackEnabled,
            boolean coreDemoFallbackEnabled,
            Clock clock) {
        this.brokerConnection = brokerConnection;
        this.redisClient = redisClient;
        this.httpTransport = httpTransport;
        this.simulationService = simulationService;
        this.coreBaseUrl = normalizeBaseUrl(coreBaseUrl);
        this.brokerFallbackEnabled = brokerFallbackEnabled;
        this.redisFallbackEnabled = redisFallbackEnabled;
        this.coreDemoFallbackEnabled = coreDemoFallbackEnabled;
        this.clock = Objects.requireNonNullElseGet(clock, Clock::systemUTC);
    }

    public TelemetryHealthReport checkHealth() {
        List<DependencyStatus> dependencies = List.of(
                checkBroker(),
                checkRedis(),
                checkCore()
        );
        String overallStatus = resolveOverallStatus(dependencies);
        boolean simulationRunning = simulationService != null && simulationService.isRunning();
        return new TelemetryHealthReport(
                overallStatus,
                SERVICE_NAME,
                Instant.now(clock),
                simulationRunning,
                dependencies
        );
    }

    DependencyStatus checkBroker() {
        if (brokerConnection == null) {
            return new DependencyStatus("message-broker", false, brokerFallbackEnabled,
                    "No MessageBrokerConnection bean configured");
        }
        try {
            boolean connected = brokerConnection.isConnected();
            String type = brokerConnection.getBrokerType();
            String detail = connected
                    ? "Connected (" + type + ")"
                    : fallbackDetail(brokerFallbackEnabled, "in-memory bus");
            return new DependencyStatus("message-broker", connected, brokerFallbackEnabled, detail);
        } catch (RuntimeException ex) {
            return new DependencyStatus("message-broker", false, brokerFallbackEnabled,
                    "Probe failed: " + ex.getMessage());
        }
    }

    DependencyStatus checkRedis() {
        if (redisClient == null) {
            return new DependencyStatus("redis-store", false, redisFallbackEnabled,
                    "No TelemetryRedisClient bean configured");
        }
        try {
            boolean reachable = redisClient.ping();
            String detail = reachable
                    ? "Reachable (PING -> PONG)"
                    : fallbackDetail(redisFallbackEnabled, "in-memory projection store");
            return new DependencyStatus("redis-store", reachable, redisFallbackEnabled, detail);
        } catch (RuntimeException ex) {
            return new DependencyStatus("redis-store", false, redisFallbackEnabled,
                    "Probe failed: " + ex.getMessage());
        }
    }

    DependencyStatus checkCore() {
        if (httpTransport == null) {
            return new DependencyStatus("core-service", false, coreDemoFallbackEnabled,
                    "No HttpTextTransport configured");
        }
        try {
            boolean reachable = httpTransport.get(coreBaseUrl + "/api/v1/houses").isPresent();
            String detail = reachable
                    ? "Reachable (" + coreBaseUrl + ")"
                    : fallbackDetail(coreDemoFallbackEnabled, "demo house catalog");
            return new DependencyStatus("core-service", reachable, coreDemoFallbackEnabled, detail);
        } catch (RuntimeException ex) {
            return new DependencyStatus("core-service", false, coreDemoFallbackEnabled,
                    "Probe failed: " + ex.getMessage());
        }
    }

    private static String resolveOverallStatus(List<DependencyStatus> dependencies) {
        boolean hardFailure = dependencies.stream()
                .anyMatch(dep -> !dep.healthy() && !dep.fallbackAvailable());
        if (hardFailure) {
            return "DOWN";
        }
        boolean degraded = dependencies.stream().anyMatch(dep -> !dep.healthy());
        return degraded ? "DEGRADED" : "UP";
    }

    private static String fallbackDetail(boolean fallbackEnabled, String fallbackName) {
        return fallbackEnabled
                ? "Unreachable (" + fallbackName + " fallback active)"
                : "Unreachable (fallback disabled)";
    }

    private static String normalizeBaseUrl(String raw) {
        String value = (raw == null || raw.isBlank()) ? "http://localhost:8080" : raw.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}

package EnergyCommunity.deployment;

import EnergyCommunity.core.telemetry.simulation.TelemetrySimulationService;
import EnergyCommunity.messageBroker.connection.MessageBrokerConnection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

import java.util.Objects;

/**
 * Coordinates Telemetry Service startup dependency verification and graceful shutdown
 * (stopping the simulation engine before disconnecting the message broker).
 */
public class TelemetryLifecycleOrchestrator implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(TelemetryLifecycleOrchestrator.class);
    private static final int LIFECYCLE_PHASE = Integer.MAX_VALUE - 100;

    private final DependencyHealthChecker healthChecker;
    private final MessageBrokerConnection brokerConnection;
    private final TelemetrySimulationService simulationService;

    private volatile boolean running = false;

    public TelemetryLifecycleOrchestrator(
            DependencyHealthChecker healthChecker,
            MessageBrokerConnection brokerConnection,
            TelemetrySimulationService simulationService) {
        this.healthChecker = Objects.requireNonNull(healthChecker, "healthChecker must not be null");
        this.brokerConnection = brokerConnection;
        this.simulationService = simulationService;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        connectBrokerQuietly();
        TelemetryHealthReport report = healthChecker.checkHealth();
        logStartupReport(report);
        running = true;
    }

    @Override
    public synchronized void stop() {
        if (!running) {
            return;
        }
        log.info("Shutting down Telemetry Service lifecycle components...");
        stopSimulationQuietly();
        disconnectBrokerQuietly();
        running = false;
        log.info("Telemetry Service shutdown completed cleanly.");
    }

    @Override
    public void stop(Runnable callback) {
        try {
            stop();
        } finally {
            callback.run();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return LIFECYCLE_PHASE;
    }

    private void connectBrokerQuietly() {
        if (brokerConnection == null) {
            return;
        }
        try {
            brokerConnection.connect();
        } catch (RuntimeException ex) {
            log.warn("Broker connection attempt during startup failed: {}", ex.getMessage());
        }
    }

    private void stopSimulationQuietly() {
        if (simulationService == null) {
            return;
        }
        try {
            if (simulationService.isRunning()) {
                simulationService.stopSimulation();
                log.info("Stopped background telemetry simulation loop.");
            }
        } catch (RuntimeException ex) {
            log.warn("Failed to stop telemetry simulation cleanly: {}", ex.getMessage());
        }
    }

    private void disconnectBrokerQuietly() {
        if (brokerConnection == null) {
            return;
        }
        try {
            brokerConnection.disconnect();
            log.info("Disconnected {} message broker connection.", brokerConnection.getBrokerType());
        } catch (RuntimeException ex) {
            log.warn("Failed to disconnect message broker cleanly: {}", ex.getMessage());
        }
    }

    private void logStartupReport(TelemetryHealthReport report) {
        log.info("Telemetry Service readiness status: {} (checkedAt={})", report.status(), report.checkedAt());
        for (DependencyStatus dep : report.dependencies()) {
            log.info(" - Dependency [{}]: healthy={} | {}", dep.name(), dep.healthy(), dep.detail());
        }
    }
}

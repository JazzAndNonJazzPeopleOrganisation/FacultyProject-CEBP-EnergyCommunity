package EnergyCommunity.deployment;

import EnergyCommunity.core.telemetry.client.impl.HttpTextTransport;
import EnergyCommunity.core.telemetry.client.impl.JavaNetHttpTextTransport;
import EnergyCommunity.core.telemetry.config.TelemetryCoreClientProperties;
import EnergyCommunity.core.telemetry.config.TelemetryStoreProperties;
import EnergyCommunity.core.telemetry.repository.impl.TelemetryRedisClient;
import EnergyCommunity.core.telemetry.simulation.TelemetrySimulationService;
import EnergyCommunity.messageBroker.config.BrokerProperties;
import EnergyCommunity.messageBroker.connection.MessageBrokerConnection;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.time.Clock;

/**
 * Spring configuration wiring deployment health probes and lifecycle orchestration
 * when running under the {@code telemetry} profile.
 */
@Configuration
@Profile("telemetry")
public class TelemetryDeploymentConfig {

    @Bean
    @ConditionalOnMissingBean
    public DependencyHealthChecker dependencyHealthChecker(
            ObjectProvider<MessageBrokerConnection> brokerConnectionProvider,
            ObjectProvider<TelemetryRedisClient> redisClientProvider,
            ObjectProvider<TelemetrySimulationService> simulationServiceProvider,
            ObjectProvider<BrokerProperties> brokerPropertiesProvider,
            ObjectProvider<TelemetryStoreProperties> storePropertiesProvider,
            ObjectProvider<TelemetryCoreClientProperties> corePropertiesProvider,
            ObjectProvider<Clock> clockProvider) {
        BrokerProperties brokerProps = brokerPropertiesProvider.getIfAvailable(BrokerProperties::new);
        TelemetryStoreProperties storeProps = storePropertiesProvider.getIfAvailable(TelemetryStoreProperties::new);
        TelemetryCoreClientProperties coreProps = corePropertiesProvider.getIfAvailable(TelemetryCoreClientProperties::new);
        HttpTextTransport transport = new JavaNetHttpTextTransport(coreProps.getRequestTimeout());

        return new DependencyHealthChecker(
                brokerConnectionProvider.getIfAvailable(),
                redisClientProvider.getIfAvailable(),
                transport,
                simulationServiceProvider.getIfAvailable(),
                coreProps.getBaseUrl(),
                brokerProps.isInMemoryFallbackEnabled(),
                storeProps.isInMemoryFallbackEnabled(),
                coreProps.isDemoFallbackEnabled(),
                clockProvider.getIfAvailable(Clock::systemUTC)
        );
    }

    @Bean
    @ConditionalOnMissingBean
    public TelemetryLifecycleOrchestrator telemetryLifecycleOrchestrator(
            DependencyHealthChecker healthChecker,
            ObjectProvider<MessageBrokerConnection> brokerConnectionProvider,
            ObjectProvider<TelemetrySimulationService> simulationServiceProvider) {
        return new TelemetryLifecycleOrchestrator(
                healthChecker,
                brokerConnectionProvider.getIfAvailable(),
                simulationServiceProvider.getIfAvailable()
        );
    }
}

package EnergyCommunity.messageBroker.config;

import EnergyCommunity.messageBroker.topology.BrokerTopicRoute;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Externalized configuration options for the RabbitMQ topic-based message broker layer.
 */
@ConfigurationProperties(prefix = "energy.broker")
public class BrokerProperties {

    private String host = "localhost";
    private int port = 5672;
    private String username = "guest";
    private String password = "guest";
    private String virtualHost = "/";
    private String exchangeName = "energy.community.topic";
    private String queuePrefix = "telemetry";
    private long recoveryIntervalMs = 10_000L;
    private boolean listenerAutoStartup = true;
    private boolean inMemoryFallbackEnabled = true;

    public String queueNameFor(BrokerTopicRoute route) {
        return route.queueName(queuePrefix);
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        if (host != null && !host.isBlank()) {
            this.host = host.trim();
        }
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        if (port > 0) {
            this.port = port;
        }
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        if (username != null && !username.isBlank()) {
            this.username = username.trim();
        }
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        if (password != null) {
            this.password = password;
        }
    }

    public String getVirtualHost() {
        return virtualHost;
    }

    public void setVirtualHost(String virtualHost) {
        if (virtualHost != null && !virtualHost.isBlank()) {
            this.virtualHost = virtualHost.trim();
        }
    }

    public String getExchangeName() {
        return exchangeName;
    }

    public void setExchangeName(String exchangeName) {
        if (exchangeName != null && !exchangeName.isBlank()) {
            this.exchangeName = exchangeName.trim();
        }
    }

    public String getQueuePrefix() {
        return queuePrefix;
    }

    public void setQueuePrefix(String queuePrefix) {
        if (queuePrefix != null && !queuePrefix.isBlank()) {
            this.queuePrefix = queuePrefix.trim();
        }
    }

    public long getRecoveryIntervalMs() {
        return recoveryIntervalMs;
    }

    public void setRecoveryIntervalMs(long recoveryIntervalMs) {
        if (recoveryIntervalMs > 0) {
            this.recoveryIntervalMs = recoveryIntervalMs;
        }
    }

    public boolean isListenerAutoStartup() {
        return listenerAutoStartup;
    }

    public void setListenerAutoStartup(boolean listenerAutoStartup) {
        this.listenerAutoStartup = listenerAutoStartup;
    }

    public boolean isInMemoryFallbackEnabled() {
        return inMemoryFallbackEnabled;
    }

    public void setInMemoryFallbackEnabled(boolean inMemoryFallbackEnabled) {
        this.inMemoryFallbackEnabled = inMemoryFallbackEnabled;
    }
}

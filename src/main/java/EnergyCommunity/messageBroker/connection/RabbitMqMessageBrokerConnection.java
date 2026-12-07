package EnergyCommunity.messageBroker.connection;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;

import java.util.Objects;

/**
 * RabbitMQ implementation of {@link MessageBrokerConnection} backed by Spring AMQP's
 * {@link ConnectionFactory}. Supports graceful connection verification and cleanup.
 */
public class RabbitMqMessageBrokerConnection implements MessageBrokerConnection {

    private static final Logger log = LoggerFactory.getLogger(RabbitMqMessageBrokerConnection.class);
    public static final String BROKER_TYPE = "RabbitMQ";

    private final ConnectionFactory connectionFactory;
    private final boolean suppressConnectErrors;
    private volatile Connection activeConnection;

    public RabbitMqMessageBrokerConnection(ConnectionFactory connectionFactory, boolean suppressConnectErrors) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "connectionFactory must not be null");
        this.suppressConnectErrors = suppressConnectErrors;
    }

    public RabbitMqMessageBrokerConnection(ConnectionFactory connectionFactory) {
        this(connectionFactory, true);
    }

    @Override
    public synchronized void connect() {
        if (hasOpenConnection()) {
            return;
        }
        try {
            this.activeConnection = connectionFactory.createConnection();
            log.info("Connected to RabbitMQ message broker ({})", describeEndpoint());
        } catch (AmqpException ex) {
            this.activeConnection = null;
            handleConnectFailure(ex);
        }
    }

    @Override
    @PreDestroy
    public synchronized void disconnect() {
        closeActiveConnection();
        if (connectionFactory instanceof CachingConnectionFactory cachingFactory) {
            cachingFactory.resetConnection();
        }
    }

    @Override
    public synchronized boolean isConnected() {
        if (hasOpenConnection()) {
            return true;
        }
        return probeConnectionQuietly();
    }

    @Override
    public String getBrokerType() {
        return BROKER_TYPE;
    }

    private boolean hasOpenConnection() {
        return activeConnection != null && activeConnection.isOpen();
    }

    private boolean probeConnectionQuietly() {
        try {
            this.activeConnection = connectionFactory.createConnection();
            return hasOpenConnection();
        } catch (AmqpException ex) {
            this.activeConnection = null;
            return false;
        }
    }

    private void closeActiveConnection() {
        if (activeConnection == null) {
            return;
        }
        try {
            activeConnection.close();
        } catch (Exception ex) {
            log.debug("Ignored error while closing RabbitMQ connection: {}", ex.getMessage());
        } finally {
            activeConnection = null;
        }
    }

    private void handleConnectFailure(AmqpException ex) {
        if (suppressConnectErrors) {
            log.warn("RabbitMQ broker unreachable at {} ({}); continuing with resilient fallback enabled.",
                    describeEndpoint(), ex.getMessage());
            return;
        }
        throw ex;
    }

    private String describeEndpoint() {
        return connectionFactory.getHost() + ":" + connectionFactory.getPort();
    }
}

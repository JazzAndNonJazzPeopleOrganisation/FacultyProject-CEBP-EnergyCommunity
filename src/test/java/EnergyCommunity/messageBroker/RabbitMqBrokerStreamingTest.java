package EnergyCommunity.messageBroker;

import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.model.BatteryStatus;
import EnergyCommunity.messageBroker.config.BrokerProperties;
import EnergyCommunity.messageBroker.connection.RabbitMqMessageBrokerConnection;
import EnergyCommunity.messageBroker.consumer.RabbitMqTelemetryListener;
import EnergyCommunity.messageBroker.consumer.TelemetryEventConsumer;
import EnergyCommunity.messageBroker.event.BatteryTelemetryEvent;
import EnergyCommunity.messageBroker.event.DynamicPriceEvent;
import EnergyCommunity.messageBroker.event.EvProximityEvent;
import EnergyCommunity.messageBroker.event.MeterReadingEvent;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import EnergyCommunity.messageBroker.event.SolarGenerationEvent;
import EnergyCommunity.messageBroker.producer.InMemoryTelemetryEventBus;
import EnergyCommunity.messageBroker.producer.RabbitMqTelemetryEventPublisher;
import EnergyCommunity.messageBroker.topology.BrokerTopicRoute;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionListener;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;

import java.lang.reflect.Proxy;
import java.net.ConnectException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RabbitMqBrokerStreamingTest {

    @Test
    void topicRoutesGenerateHierarchicalRoutingKeysAndQueueNames() {
        assertEquals("energy.telemetry.meter.42", BrokerTopicRoute.METER_READING.routingKeyForHouse(42L));
        assertEquals("energy.telemetry.meter.unknown", BrokerTopicRoute.METER_READING.routingKeyForHouse(null));
        assertEquals("energy.telemetry.meter.*", BrokerTopicRoute.METER_READING.bindingPattern());
        assertEquals("energy.market.price", BrokerTopicRoute.DYNAMIC_PRICE.routingKeyForHouse(99L));
        assertEquals("energy.market.price", BrokerTopicRoute.DYNAMIC_PRICE.bindingPattern());
        assertEquals("custom.ev.proximity.queue", BrokerTopicRoute.EV_PROXIMITY.queueName("custom"));
        assertEquals("telemetry.proposal.accepted.queue", BrokerTopicRoute.PROPOSAL_ACCEPTED.queueName(" "));
    }

    @Test
    void publisherSendsAllSixEventTypesWithSemanticTopicRoutingKeys() {
        List<SentRecord> published = new ArrayList<>();
        org.springframework.amqp.rabbit.core.RabbitOperations rabbitOps = createRecordingRabbitOperations(published, false);
        InMemoryTelemetryEventBus fallback = new InMemoryTelemetryEventBus();
        RabbitMqTelemetryEventPublisher publisher = new RabbitMqTelemetryEventPublisher(
                rabbitOps, "energy.community.topic", fallback, true
        );

        Instant now = Instant.parse("2026-12-08T12:00:00Z");
        MeterReadingEvent meter = new MeterReadingEvent(1L, 2.3, now);
        SolarGenerationEvent solar = new SolarGenerationEvent(1L, 4.7, now);
        BatteryTelemetryEvent battery = new BatteryTelemetryEvent(1L, 10L, 76.0, 1.5, BatteryStatus.CHARGING, now);
        DynamicPriceEvent price = new DynamicPriceEvent(0.32, now);
        EvProximityEvent ev = new EvProximityEvent(1L, 5L, EvProximityEvent.ProximityType.APPROACHING_HOME, now);
        ProposalAcceptedEvent proposal = new ProposalAcceptedEvent(
                "prop-1", 1L, 5L, BatteryActionType.SELL_TO_GRID, 40, now.plusSeconds(3600), 4.80, now
        );

        publisher.publishMeterReading(meter);
        publisher.publishSolarGeneration(solar);
        publisher.publishBatteryTelemetry(battery);
        publisher.publishDynamicPrice(price);
        publisher.publishEvProximity(ev);
        publisher.publishProposalAccepted(proposal);

        assertEquals(6, published.size());
        assertEquals(new SentRecord("energy.community.topic", "energy.telemetry.meter.1", meter), published.get(0));
        assertEquals(new SentRecord("energy.community.topic", "energy.telemetry.solar.1", solar), published.get(1));
        assertEquals(new SentRecord("energy.community.topic", "energy.telemetry.battery.1", battery), published.get(2));
        assertEquals(new SentRecord("energy.community.topic", "energy.market.price", price), published.get(3));
        assertEquals(new SentRecord("energy.community.topic", "energy.ev.proximity.1", ev), published.get(4));
        assertEquals(new SentRecord("energy.community.topic", "energy.proposal.accepted.1", proposal), published.get(5));
    }

    @Test
    void publisherFallsBackToInMemoryBusWhenRabbitMqThrowsAmqpException() {
        org.springframework.amqp.rabbit.core.RabbitOperations failingOps = createRecordingRabbitOperations(new ArrayList<>(), true);

        AtomicInteger receivedCount = new AtomicInteger();
        TelemetryEventConsumer consumer = new NoOpConsumer() {
            @Override
            public void onMeterReading(MeterReadingEvent event) {
                receivedCount.incrementAndGet();
            }
        };

        InMemoryTelemetryEventBus fallback = new InMemoryTelemetryEventBus();
        fallback.registerConsumer(consumer);

        RabbitMqTelemetryEventPublisher resilientPublisher = new RabbitMqTelemetryEventPublisher(
                failingOps, "energy.community.topic", fallback, true
        );
        MeterReadingEvent event = new MeterReadingEvent(7L, 1.9, Instant.now());
        resilientPublisher.publishMeterReading(event);
        assertEquals(1, receivedCount.get());

        RabbitMqTelemetryEventPublisher strictPublisher = new RabbitMqTelemetryEventPublisher(
                failingOps, "energy.community.topic", fallback, false
        );
        assertThrows(AmqpConnectException.class, () -> strictPublisher.publishMeterReading(event));
        assertThrows(NullPointerException.class, () -> resilientPublisher.publishMeterReading(null));
    }

    @Test
    void connectionAndListenerManageLifecycleAndDispatchCleanly() {
        AtomicBoolean open = new AtomicBoolean(true);
        AtomicBoolean closed = new AtomicBoolean(false);
        Connection fakeConnection = new Connection() {
            @Override
            public Channel createChannel(boolean transactional) {
                return null;
            }

            @Override
            public void close() {
                open.set(false);
                closed.set(true);
            }

            @Override
            public boolean isOpen() {
                return open.get();
            }

            @Override
            public int getLocalPort() {
                return 5672;
            }

            @Override
            public com.rabbitmq.client.Connection getDelegate() {
                return null;
            }

            @Override
            public void addBlockedListener(com.rabbitmq.client.BlockedListener listener) {
            }

            @Override
            public boolean removeBlockedListener(com.rabbitmq.client.BlockedListener listener) {
                return false;
            }
        };

        ConnectionFactory fakeFactory = new ConnectionFactory() {
            @Override
            public Connection createConnection() {
                return fakeConnection;
            }

            @Override
            public String getHost() {
                return "localhost";
            }

            @Override
            public int getPort() {
                return 5672;
            }

            @Override
            public String getVirtualHost() {
                return "/";
            }

            @Override
            public String getUsername() {
                return "guest";
            }

            @Override
            public void addConnectionListener(ConnectionListener listener) {
            }

            @Override
            public boolean removeConnectionListener(ConnectionListener listener) {
                return false;
            }

            @Override
            public void clearConnectionListeners() {
            }
        };

        RabbitMqMessageBrokerConnection brokerConnection = new RabbitMqMessageBrokerConnection(fakeFactory, false);
        brokerConnection.connect();
        assertTrue(brokerConnection.isConnected());
        assertEquals("RabbitMQ", brokerConnection.getBrokerType());
        brokerConnection.disconnect();
        assertTrue(closed.get());

        AtomicInteger meterHandled = new AtomicInteger();
        TelemetryEventConsumer delegate = new NoOpConsumer() {
            @Override
            public void onMeterReading(MeterReadingEvent event) {
                meterHandled.incrementAndGet();
            }
        };
        RabbitMqTelemetryListener listener = new RabbitMqTelemetryListener(delegate);
        listener.handleMeterReading(new MeterReadingEvent(1L, 1.4, Instant.now()));
        listener.handleMeterReading(null);
        assertEquals(1, meterHandled.get());
    }

    @Test
    void liveRabbitMqTopicExchangeRoundTripWhenLocalBrokerIsReachable() {
        BrokerProperties props = new BrokerProperties();
        CachingConnectionFactory cf = new CachingConnectionFactory(props.getHost(), props.getPort());
        cf.setUsername(props.getUsername());
        cf.setPassword(props.getPassword());

        RabbitMqMessageBrokerConnection connection = new RabbitMqMessageBrokerConnection(cf, true);
        Assumptions.assumeTrue(connection.isConnected(), "Skipping live socket round-trip because local RabbitMQ is unavailable");

        String testExchangeName = "energy.test.topic." + UUID.randomUUID();
        String testQueueName = "telemetry.test.meter." + UUID.randomUUID();
        RabbitAdmin admin = new RabbitAdmin(cf);
        TopicExchange exchange = new TopicExchange(testExchangeName, false, true);
        Queue queue = QueueBuilder.nonDurable(testQueueName).autoDelete().build();
        Binding binding = BindingBuilder.bind(queue).to(exchange).with(BrokerTopicRoute.METER_READING.bindingPattern());

        try {
            admin.declareExchange(exchange);
            admin.declareQueue(queue);
            admin.declareBinding(binding);

            ObjectMapper mapper = new ObjectMapper()
                    .registerModule(new JavaTimeModule())
                    .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            RabbitTemplate template = new RabbitTemplate(cf);
            template.setMessageConverter(new Jackson2JsonMessageConverter(mapper));

            RabbitMqTelemetryEventPublisher publisher = new RabbitMqTelemetryEventPublisher(
                    template, testExchangeName, new InMemoryTelemetryEventBus(), false
            );
            MeterReadingEvent sent = new MeterReadingEvent(33L, 3.75, Instant.parse("2026-12-08T15:30:00Z"));
            publisher.publishMeterReading(sent);

            Object received = template.receiveAndConvert(testQueueName, 3000);
            assertNotNull(received, "Expected MeterReadingEvent routed through RabbitMQ TopicExchange");
            assertInstanceOf(MeterReadingEvent.class, received);
            assertEquals(sent, received);
        } finally {
            try {
                admin.deleteQueue(testQueueName);
                admin.deleteExchange(testExchangeName);
            } catch (Exception ignored) {
            }
            connection.disconnect();
            cf.destroy();
        }
    }

    private static org.springframework.amqp.rabbit.core.RabbitOperations createRecordingRabbitOperations(
            List<SentRecord> target, boolean failOnSend) {
        return (org.springframework.amqp.rabbit.core.RabbitOperations) Proxy.newProxyInstance(
                RabbitMqBrokerStreamingTest.class.getClassLoader(),
                new Class<?>[]{org.springframework.amqp.rabbit.core.RabbitOperations.class},
                (proxy, method, args) -> {
                    if ("convertAndSend".equals(method.getName()) && args != null && args.length == 3) {
                        if (failOnSend) {
                            throw new AmqpConnectException(new ConnectException("Broker offline"));
                        }
                        target.add(new SentRecord((String) args[0], (String) args[1], args[2]));
                    }
                    return null;
                }
        );
    }

    private record SentRecord(String exchange, String routingKey, Object payload) {
    }

    private static class NoOpConsumer implements TelemetryEventConsumer {
        @Override public void onMeterReading(MeterReadingEvent event) {}
        @Override public void onSolarGeneration(SolarGenerationEvent event) {}
        @Override public void onBatteryTelemetry(BatteryTelemetryEvent event) {}
        @Override public void onDynamicPrice(DynamicPriceEvent event) {}
        @Override public void onEvProximity(EvProximityEvent event) {}
        @Override public void onProposalAccepted(ProposalAcceptedEvent event) {}
    }
}

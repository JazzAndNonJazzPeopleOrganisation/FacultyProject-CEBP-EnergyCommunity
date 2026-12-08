package EnergyCommunity.messageBroker.producer;

import EnergyCommunity.messageBroker.event.BatteryTelemetryEvent;
import EnergyCommunity.messageBroker.event.DynamicPriceEvent;
import EnergyCommunity.messageBroker.event.EvProximityEvent;
import EnergyCommunity.messageBroker.event.MeterReadingEvent;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import EnergyCommunity.messageBroker.event.SolarGenerationEvent;
import EnergyCommunity.messageBroker.topology.BrokerTopicRoute;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitOperations;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Publishes telemetry, geolocation, dynamic price, and proposal acceptance events
 * to a RabbitMQ {@code TopicExchange} using hierarchical routing keys.
 * <p>
 * If RabbitMQ is temporarily unreachable and fallback is enabled, events are
 * transparently dispatched through a fallback {@link TelemetryEventPublisher}.
 */
public class RabbitMqTelemetryEventPublisher implements TelemetryEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitMqTelemetryEventPublisher.class);

    private final RabbitOperations rabbitOperations;
    private final String exchangeName;
    private final TelemetryEventPublisher fallbackPublisher;
    private final boolean fallbackEnabled;

    public RabbitMqTelemetryEventPublisher(
            RabbitOperations rabbitOperations,
            String exchangeName,
            TelemetryEventPublisher fallbackPublisher,
            boolean fallbackEnabled) {
        this.rabbitOperations = Objects.requireNonNull(rabbitOperations, "rabbitOperations must not be null");
        this.exchangeName = validateExchange(exchangeName);
        this.fallbackPublisher = fallbackPublisher;
        this.fallbackEnabled = fallbackEnabled && fallbackPublisher != null;
    }

    @Override
    public void publishMeterReading(MeterReadingEvent event) {
        Objects.requireNonNull(event, "MeterReadingEvent must not be null");
        dispatch(
                BrokerTopicRoute.METER_READING.routingKeyForHouse(event.houseId()),
                event,
                fallback -> fallback.publishMeterReading(event)
        );
    }

    @Override
    public void publishSolarGeneration(SolarGenerationEvent event) {
        Objects.requireNonNull(event, "SolarGenerationEvent must not be null");
        dispatch(
                BrokerTopicRoute.SOLAR_GENERATION.routingKeyForHouse(event.houseId()),
                event,
                fallback -> fallback.publishSolarGeneration(event)
        );
    }

    @Override
    public void publishBatteryTelemetry(BatteryTelemetryEvent event) {
        Objects.requireNonNull(event, "BatteryTelemetryEvent must not be null");
        dispatch(
                BrokerTopicRoute.BATTERY_TELEMETRY.routingKeyForHouse(event.houseId()),
                event,
                fallback -> fallback.publishBatteryTelemetry(event)
        );
    }

    @Override
    public void publishDynamicPrice(DynamicPriceEvent event) {
        Objects.requireNonNull(event, "DynamicPriceEvent must not be null");
        dispatch(
                BrokerTopicRoute.DYNAMIC_PRICE.routingKey(),
                event,
                fallback -> fallback.publishDynamicPrice(event)
        );
    }

    @Override
    public void publishEvProximity(EvProximityEvent event) {
        Objects.requireNonNull(event, "EvProximityEvent must not be null");
        dispatch(
                BrokerTopicRoute.EV_PROXIMITY.routingKeyForHouse(event.houseId()),
                event,
                fallback -> fallback.publishEvProximity(event)
        );
    }

    @Override
    public void publishProposalAccepted(ProposalAcceptedEvent event) {
        Objects.requireNonNull(event, "ProposalAcceptedEvent must not be null");
        dispatch(
                BrokerTopicRoute.PROPOSAL_ACCEPTED.routingKeyForHouse(event.houseId()),
                event,
                fallback -> fallback.publishProposalAccepted(event)
        );
    }

    private void dispatch(String routingKey, Object payload, Consumer<TelemetryEventPublisher> fallbackCall) {
        try {
            rabbitOperations.convertAndSend(exchangeName, routingKey, payload);
        } catch (AmqpException ex) {
            if (!fallbackEnabled) {
                throw ex;
            }
            log.debug("RabbitMQ publish failed for key '{}'; routing via in-memory fallback ({})",
                    routingKey, ex.getMessage());
            fallbackCall.accept(fallbackPublisher);
        }
    }

    private static String validateExchange(String exchangeName) {
        if (exchangeName == null || exchangeName.isBlank()) {
            throw new IllegalArgumentException("exchangeName must not be blank");
        }
        return exchangeName.trim();
    }
}

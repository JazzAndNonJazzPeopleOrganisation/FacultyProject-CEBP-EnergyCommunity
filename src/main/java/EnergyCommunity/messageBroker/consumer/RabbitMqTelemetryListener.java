package EnergyCommunity.messageBroker.consumer;

import EnergyCommunity.messageBroker.event.BatteryTelemetryEvent;
import EnergyCommunity.messageBroker.event.DynamicPriceEvent;
import EnergyCommunity.messageBroker.event.EvProximityEvent;
import EnergyCommunity.messageBroker.event.MeterReadingEvent;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import EnergyCommunity.messageBroker.event.SolarGenerationEvent;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Spring AMQP listener adapter bridging RabbitMQ durable queues bound to the
 * {@code TopicExchange} into the domain {@link TelemetryEventConsumer} contract.
 */
@Component
@Profile("telemetry")
public class RabbitMqTelemetryListener {

    private final TelemetryEventConsumer delegate;

    public RabbitMqTelemetryListener(TelemetryEventConsumer delegate) {
        this.delegate = Objects.requireNonNull(delegate, "TelemetryEventConsumer delegate must not be null");
    }

    @RabbitListener(queues = "${energy.broker.queue-prefix:telemetry}.meter.queue")
    public void handleMeterReading(MeterReadingEvent event) {
        if (event != null) {
            delegate.onMeterReading(event);
        }
    }

    @RabbitListener(queues = "${energy.broker.queue-prefix:telemetry}.solar.queue")
    public void handleSolarGeneration(SolarGenerationEvent event) {
        if (event != null) {
            delegate.onSolarGeneration(event);
        }
    }

    @RabbitListener(queues = "${energy.broker.queue-prefix:telemetry}.battery.queue")
    public void handleBatteryTelemetry(BatteryTelemetryEvent event) {
        if (event != null) {
            delegate.onBatteryTelemetry(event);
        }
    }

    @RabbitListener(queues = "${energy.broker.queue-prefix:telemetry}.price.queue")
    public void handleDynamicPrice(DynamicPriceEvent event) {
        if (event != null) {
            delegate.onDynamicPrice(event);
        }
    }

    @RabbitListener(queues = "${energy.broker.queue-prefix:telemetry}.ev.proximity.queue")
    public void handleEvProximity(EvProximityEvent event) {
        if (event != null) {
            delegate.onEvProximity(event);
        }
    }

    @RabbitListener(queues = "${energy.broker.queue-prefix:telemetry}.proposal.accepted.queue")
    public void handleProposalAccepted(ProposalAcceptedEvent event) {
        if (event != null) {
            delegate.onProposalAccepted(event);
        }
    }
}

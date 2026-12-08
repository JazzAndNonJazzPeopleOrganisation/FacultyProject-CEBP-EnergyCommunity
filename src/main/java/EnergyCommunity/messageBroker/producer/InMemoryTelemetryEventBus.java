package EnergyCommunity.messageBroker.producer;

import EnergyCommunity.messageBroker.consumer.TelemetryEventConsumer;
import EnergyCommunity.messageBroker.event.BatteryTelemetryEvent;
import EnergyCommunity.messageBroker.event.DynamicPriceEvent;
import EnergyCommunity.messageBroker.event.EvProximityEvent;
import EnergyCommunity.messageBroker.event.MeterReadingEvent;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import EnergyCommunity.messageBroker.event.SolarGenerationEvent;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Thread-safe in-process event bus implementing {@link TelemetryEventPublisher}.
 * Used for pure-Java assembly via {@code TelemetryFactory}, deterministic unit tests,
 * and automatic offline fallback when an external RabbitMQ broker is unreachable.
 */
public class InMemoryTelemetryEventBus implements TelemetryEventPublisher {

    private final List<TelemetryEventConsumer> consumers = new CopyOnWriteArrayList<>();

    public InMemoryTelemetryEventBus() {
    }

    public InMemoryTelemetryEventBus(List<TelemetryEventConsumer> initialConsumers) {
        if (initialConsumers != null) {
            initialConsumers.stream().filter(Objects::nonNull).forEach(consumers::add);
        }
    }

    public void registerConsumer(TelemetryEventConsumer consumer) {
        if (consumer != null && !consumers.contains(consumer)) {
            consumers.add(consumer);
        }
    }

    public void unregisterConsumer(TelemetryEventConsumer consumer) {
        consumers.remove(consumer);
    }

    public int consumerCount() {
        return consumers.size();
    }

    @Override
    public void publishMeterReading(MeterReadingEvent event) {
        Objects.requireNonNull(event, "MeterReadingEvent must not be null");
        notifyAllConsumers(consumer -> consumer.onMeterReading(event));
    }

    @Override
    public void publishSolarGeneration(SolarGenerationEvent event) {
        Objects.requireNonNull(event, "SolarGenerationEvent must not be null");
        notifyAllConsumers(consumer -> consumer.onSolarGeneration(event));
    }

    @Override
    public void publishBatteryTelemetry(BatteryTelemetryEvent event) {
        Objects.requireNonNull(event, "BatteryTelemetryEvent must not be null");
        notifyAllConsumers(consumer -> consumer.onBatteryTelemetry(event));
    }

    @Override
    public void publishDynamicPrice(DynamicPriceEvent event) {
        Objects.requireNonNull(event, "DynamicPriceEvent must not be null");
        notifyAllConsumers(consumer -> consumer.onDynamicPrice(event));
    }

    @Override
    public void publishEvProximity(EvProximityEvent event) {
        Objects.requireNonNull(event, "EvProximityEvent must not be null");
        notifyAllConsumers(consumer -> consumer.onEvProximity(event));
    }

    @Override
    public void publishProposalAccepted(ProposalAcceptedEvent event) {
        Objects.requireNonNull(event, "ProposalAcceptedEvent must not be null");
        notifyAllConsumers(consumer -> consumer.onProposalAccepted(event));
    }

    private void notifyAllConsumers(Consumer<TelemetryEventConsumer> action) {
        for (TelemetryEventConsumer consumer : consumers) {
            action.accept(consumer);
        }
    }
}

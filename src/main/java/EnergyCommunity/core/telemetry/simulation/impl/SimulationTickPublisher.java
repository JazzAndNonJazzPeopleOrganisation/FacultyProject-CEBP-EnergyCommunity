package EnergyCommunity.core.telemetry.simulation.impl;

import EnergyCommunity.messageBroker.event.BatteryTelemetryEvent;
import EnergyCommunity.messageBroker.event.DynamicPriceEvent;
import EnergyCommunity.messageBroker.event.MeterReadingEvent;
import EnergyCommunity.messageBroker.event.SolarGenerationEvent;
import EnergyCommunity.messageBroker.producer.TelemetryEventPublisher;

import java.time.Instant;
import java.util.Objects;

/**
 * Publishes per-house meter, solar, battery telemetry events and market price ticks
 * through {@link TelemetryEventPublisher}.
 */
public class SimulationTickPublisher {

    private final TelemetryEventPublisher publisher;

    public SimulationTickPublisher(TelemetryEventPublisher publisher) {
        this.publisher = Objects.requireNonNull(publisher, "publisher must not be null");
    }

    public void publishHouseTick(
            Long houseId,
            Long batteryId,
            double consumptionKw,
            double solarProductionKw,
            BatteryStateModel.BatteryStepResult batteryResult,
            Instant timestamp) {
        publisher.publishMeterReading(new MeterReadingEvent(houseId, consumptionKw, timestamp));
        publisher.publishSolarGeneration(new SolarGenerationEvent(houseId, solarProductionKw, timestamp));
        publisher.publishBatteryTelemetry(new BatteryTelemetryEvent(
                houseId,
                batteryId,
                batteryResult.nextSocPercent(),
                batteryResult.powerKw(),
                batteryResult.status(),
                timestamp
        ));
    }

    public void publishMarketPrice(double priceEurPerKwh, Instant timestamp) {
        publisher.publishDynamicPrice(new DynamicPriceEvent(priceEurPerKwh, timestamp));
    }
}

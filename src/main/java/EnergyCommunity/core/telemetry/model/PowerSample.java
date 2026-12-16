package EnergyCommunity.core.telemetry.model;

import java.time.Instant;

/**
 * Immutable time-series sample pairing instantaneous household power demand
 * and solar generation at a specific timestamp.
 *
 * @param houseId           Identifier of the house
 * @param consumptionKw     Instantaneous power demand in kW
 * @param solarProductionKw Instantaneous solar generation in kW
 * @param timestamp         Measurement timestamp
 */
public record PowerSample(
        Long houseId,
        double consumptionKw,
        double solarProductionKw,
        Instant timestamp
) {
}

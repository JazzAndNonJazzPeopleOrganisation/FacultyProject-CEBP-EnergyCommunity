package EnergyCommunity.core.telemetry.model;

/**
 * Enriched simulation profile pairing Core's {@link HouseHardwareConfig} with
 * battery identifier, initial state of charge, and orientation/efficiency-adjusted solar kWp.
 *
 * @param hardware                 Standard household hardware summary
 * @param primaryBatteryId         Identifier of the primary battery unit (for telemetry events)
 * @param initialChargePercentage  Initial battery state of charge in percentage (0 - 100)
 * @param effectiveSolarCapacityKw Effective solar output capacity weighted by panel orientation and efficiency
 */
public record HouseSimulationProfile(
        HouseHardwareConfig hardware,
        Long primaryBatteryId,
        double initialChargePercentage,
        double effectiveSolarCapacityKw
) {
}

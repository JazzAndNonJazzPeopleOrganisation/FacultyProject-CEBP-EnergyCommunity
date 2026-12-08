package EnergyCommunity.core.telemetry.simulation.impl;

import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * Computes realistic diurnal household electrical demand (kW) around each
 * house's configured {@code baselineConsumptionKw}.
 */
public class HouseholdLoadModel {

    private static final double DEFAULT_BASELINE_KW = 1.4;
    private static final double MIN_LOAD_KW = 0.1;

    public double computeLoadKw(HouseHardwareConfig house, Instant atTime) {
        double baseline = (house != null && house.baselineConsumptionKw() > 0.0)
                ? house.baselineConsumptionKw()
                : DEFAULT_BASELINE_KW;
        long houseId = (house != null && house.houseId() != null) ? house.houseId() : 1L;
        Instant timestamp = (atTime != null) ? atTime : Instant.now();

        ZonedDateTime utc = timestamp.atZone(ZoneOffset.UTC);
        double hourOfDay = utc.getHour() + (utc.getMinute() / 60.0) + (utc.getSecond() / 3600.0);

        double diurnalMultiplier = resolveDiurnalMultiplier(hourOfDay);
        double ripple = 1.0 + 0.06 * Math.sin((hourOfDay * Math.PI / 2.0) + (houseId * 1.1));
        double load = Math.max(MIN_LOAD_KW, baseline * diurnalMultiplier * ripple);
        return round3(load);
    }

    private static double resolveDiurnalMultiplier(double hourOfDay) {
        if (hourOfDay < 5.5) {
            return 0.55;
        }
        if (hourOfDay < 9.0) {
            return 1.25;
        }
        if (hourOfDay < 16.5) {
            return 0.90;
        }
        if (hourOfDay < 21.5) {
            return 1.65;
        }
        return 0.85;
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}

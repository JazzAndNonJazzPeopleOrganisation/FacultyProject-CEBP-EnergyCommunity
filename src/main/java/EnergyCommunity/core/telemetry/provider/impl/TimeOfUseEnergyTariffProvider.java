package EnergyCommunity.core.telemetry.provider.impl;

import EnergyCommunity.core.telemetry.config.TelemetryForecastProperties;
import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.provider.EnergyTariffProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Time-of-use dynamic electricity tariff provider aligned with the AI agent's
 * off-peak (&lt;= 0.18 EUR/kWh) and evening peak (&gt;= 0.30 EUR/kWh) decision thresholds.
 */
public class TimeOfUseEnergyTariffProvider implements EnergyTariffProvider {

    private final TelemetryForecastProperties properties;
    private final Clock clock;

    public TimeOfUseEnergyTariffProvider() {
        this(new TelemetryForecastProperties(), Clock.systemUTC());
    }

    public TimeOfUseEnergyTariffProvider(TelemetryForecastProperties properties, Clock clock) {
        this.properties = (properties != null) ? properties : new TelemetryForecastProperties();
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public List<ForecastPoint> getTariffForecast(Instant fromTime, int horizonHours) {
        int hours = Math.max(1, horizonHours);
        Instant start = (fromTime != null ? fromTime : Instant.now(clock)).truncatedTo(ChronoUnit.HOURS);

        List<ForecastPoint> points = new ArrayList<>(hours);
        for (int i = 0; i < hours; i++) {
            Instant slot = start.plus(i, ChronoUnit.HOURS);
            points.add(new ForecastPoint(slot, 0.0, tariffAt(slot)));
        }
        return List.copyOf(points);
    }

    @Override
    public double getCurrentTariff() {
        return tariffAt(Instant.now(clock));
    }

    public double tariffAt(Instant timestamp) {
        int hourUtc = (timestamp != null ? timestamp : Instant.now(clock)).atZone(ZoneOffset.UTC).getHour();
        double raw = resolveHourlyTariff(hourUtc);
        return Math.round(raw * 1000.0) / 1000.0;
    }

    private double resolveHourlyTariff(int hourUtc) {
        if (hourUtc < 7) {
            // Cheapest overnight valley at 03:00-04:00 UTC for deterministic CHARGE_FROM_GRID selection
            double offset = (hourUtc == 3 || hourUtc == 4) ? -0.01 : 0.0;
            return Math.max(0.01, properties.getOffPeakTariffEur() + offset);
        }
        if (hourUtc < 11) {
            return properties.getMorningShoulderTariffEur();
        }
        if (hourUtc < 17) {
            return properties.getMiddayTariffEur();
        }
        if (hourUtc < 22) {
            // Distinct 19:00 UTC evening peak so SELL_TO_GRID consistently targets peak hour
            double peakBoost = switch (hourUtc) {
                case 19 -> 0.03;
                case 18, 20 -> 0.01;
                default -> 0.0;
            };
            return properties.getEveningPeakTariffEur() + peakBoost;
        }
        return properties.getLateNightTariffEur();
    }
}

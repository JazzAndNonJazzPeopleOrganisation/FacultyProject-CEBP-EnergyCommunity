package EnergyCommunity.core.telemetry.provider;

import EnergyCommunity.core.telemetry.config.TelemetryForecastProperties;
import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.provider.impl.DiurnalSolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.FallbackSolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.OpenMeteoSolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.TimeOfUseEnergyTariffProvider;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SolarAndTariffProvidersTest {

    @Test
    void diurnalSolarProviderIsZeroAtNightAndPeaksAroundSolarNoon() {
        DiurnalSolarRadiationProvider provider = new DiurnalSolarRadiationProvider(950.0);

        Instant midnight = Instant.parse("2026-06-21T23:00:00Z");
        Instant solarNoon = Instant.parse("2026-06-21T10:30:00Z");

        assertEquals(0.0, provider.getInstantaneousRadiation(45.7489, 21.2087, midnight));
        double noonWm2 = provider.getInstantaneousRadiation(45.7489, 21.2087, solarNoon);
        assertTrue(noonWm2 > 700.0 && noonWm2 <= 950.0, "Expected strong summer noon irradiance, got " + noonWm2);

        List<ForecastPoint> forecast = provider.getSolarRadiationForecast(45.7489, 21.2087, midnight, 24);
        assertEquals(24, forecast.size());
    }

    @Test
    void openMeteoProviderParsesPayloadAndFallbackProtectsAgainstOutages() {
        Instant base = Instant.parse("2026-12-08T09:00:00Z");
        String openMeteoJson = """
                {
                  "hourly": {
                    "time": ["2026-12-08T09:00", "2026-12-08T10:00", "2026-12-08T11:00"],
                    "shortwave_radiation": [210.5, 420.0, 510.2]
                  }
                }
                """;

        OpenMeteoSolarRadiationProvider openMeteo = new OpenMeteoSolarRadiationProvider(
                url -> Optional.of(openMeteoJson),
                "https://api.open-meteo.com/v1/forecast"
        );
        DiurnalSolarRadiationProvider diurnal = new DiurnalSolarRadiationProvider();

        FallbackSolarRadiationProvider enabled = new FallbackSolarRadiationProvider(openMeteo, diurnal, true);
        List<ForecastPoint> points = enabled.getSolarRadiationForecast(45.7489, 21.2087, base, 3);
        assertEquals(3, points.size());
        assertEquals(210.5, points.get(0).solarRadiationWm2(), 0.001);
        assertEquals(420.0, points.get(1).solarRadiationWm2(), 0.001);

        OpenMeteoSolarRadiationProvider failingOpenMeteo = new OpenMeteoSolarRadiationProvider(
                url -> Optional.empty(),
                "https://api.open-meteo.com/v1/forecast"
        );
        FallbackSolarRadiationProvider resilient = new FallbackSolarRadiationProvider(failingOpenMeteo, diurnal, true);
        List<ForecastPoint> fallbackPoints = resilient.getSolarRadiationForecast(45.7489, 21.2087, base, 24);
        assertEquals(24, fallbackPoints.size());
        assertTrue(fallbackPoints.get(1).solarRadiationWm2() > 0.0);
    }

    @Test
    void tariffProviderStraddlesMcpOptimizationThresholds() {
        TelemetryForecastProperties props = new TelemetryForecastProperties();
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-08T19:00:00Z"), ZoneOffset.UTC);
        TimeOfUseEnergyTariffProvider tariffProvider = new TimeOfUseEnergyTariffProvider(props, fixedClock);

        double peak = tariffProvider.getCurrentTariff();
        double offPeak = tariffProvider.tariffAt(Instant.parse("2026-12-08T03:00:00Z"));
        double midday = tariffProvider.tariffAt(Instant.parse("2026-12-08T13:00:00Z"));

        assertTrue(offPeak <= 0.18, "Off-peak tariff must be <= 0.18 EUR/kWh for MCP CHARGE_FROM_GRID threshold");
        assertTrue(peak >= 0.30, "Evening peak tariff must be >= 0.30 EUR/kWh for MCP SELL_TO_GRID threshold");
        assertTrue(peak > midday && midday > offPeak);
        assertEquals(24, tariffProvider.getTariffForecast(Instant.parse("2026-12-08T00:00:00Z"), 24).size());
    }
}

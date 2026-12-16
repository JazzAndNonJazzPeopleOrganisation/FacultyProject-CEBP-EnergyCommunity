package EnergyCommunity.core.telemetry.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Externalized configuration options for solar irradiance forecasting
 * (mathematical diurnal model + optional Open-Meteo API) and dynamic grid tariffs.
 */
@ConfigurationProperties(prefix = "energy.telemetry.forecast")
public class TelemetryForecastProperties {

    private boolean openMeteoEnabled = false;
    private String openMeteoBaseUrl = "https://api.open-meteo.com/v1/forecast";
    private Duration requestTimeout = Duration.ofSeconds(5);
    private String defaultRegionName = "Timisoara";
    private double peakIrradianceWm2 = 950.0;

    private double offPeakTariffEur = 0.11;
    private double morningShoulderTariffEur = 0.24;
    private double middayTariffEur = 0.16;
    private double eveningPeakTariffEur = 0.42;
    private double lateNightTariffEur = 0.14;

    public boolean isOpenMeteoEnabled() {
        return openMeteoEnabled;
    }

    public void setOpenMeteoEnabled(boolean openMeteoEnabled) {
        this.openMeteoEnabled = openMeteoEnabled;
    }

    public String getOpenMeteoBaseUrl() {
        return openMeteoBaseUrl;
    }

    public void setOpenMeteoBaseUrl(String openMeteoBaseUrl) {
        if (openMeteoBaseUrl != null && !openMeteoBaseUrl.isBlank()) {
            this.openMeteoBaseUrl = openMeteoBaseUrl.trim();
        }
    }

    public Duration getRequestTimeout() {
        return requestTimeout;
    }

    public void setRequestTimeout(Duration requestTimeout) {
        if (requestTimeout != null && !requestTimeout.isNegative() && !requestTimeout.isZero()) {
            this.requestTimeout = requestTimeout;
        }
    }

    public String getDefaultRegionName() {
        return defaultRegionName;
    }

    public void setDefaultRegionName(String defaultRegionName) {
        if (defaultRegionName != null && !defaultRegionName.isBlank()) {
            this.defaultRegionName = defaultRegionName.trim();
        }
    }

    public double getPeakIrradianceWm2() {
        return peakIrradianceWm2;
    }

    public void setPeakIrradianceWm2(double peakIrradianceWm2) {
        if (peakIrradianceWm2 > 0.0) {
            this.peakIrradianceWm2 = peakIrradianceWm2;
        }
    }

    public double getOffPeakTariffEur() {
        return offPeakTariffEur;
    }

    public void setOffPeakTariffEur(double offPeakTariffEur) {
        if (offPeakTariffEur >= 0.0) {
            this.offPeakTariffEur = offPeakTariffEur;
        }
    }

    public double getMorningShoulderTariffEur() {
        return morningShoulderTariffEur;
    }

    public void setMorningShoulderTariffEur(double morningShoulderTariffEur) {
        if (morningShoulderTariffEur >= 0.0) {
            this.morningShoulderTariffEur = morningShoulderTariffEur;
        }
    }

    public double getMiddayTariffEur() {
        return middayTariffEur;
    }

    public void setMiddayTariffEur(double middayTariffEur) {
        if (middayTariffEur >= 0.0) {
            this.middayTariffEur = middayTariffEur;
        }
    }

    public double getEveningPeakTariffEur() {
        return eveningPeakTariffEur;
    }

    public void setEveningPeakTariffEur(double eveningPeakTariffEur) {
        if (eveningPeakTariffEur >= 0.0) {
            this.eveningPeakTariffEur = eveningPeakTariffEur;
        }
    }

    public double getLateNightTariffEur() {
        return lateNightTariffEur;
    }

    public void setLateNightTariffEur(double lateNightTariffEur) {
        if (lateNightTariffEur >= 0.0) {
            this.lateNightTariffEur = lateNightTariffEur;
        }
    }
}

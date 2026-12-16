package EnergyCommunity.core.telemetry.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Externalized configuration properties for the background sensor telemetry simulation engine.
 */
@ConfigurationProperties(prefix = "energy.telemetry.simulation")
public class TelemetrySimulationProperties {

    private boolean autoStart = true;
    private int intervalSeconds = 5;
    private Duration houseRefreshInterval = Duration.ofSeconds(30);
    private double defaultLatitude = 45.7489;
    private double defaultLongitude = 21.2087;

    public boolean isAutoStart() {
        return autoStart;
    }

    public void setAutoStart(boolean autoStart) {
        this.autoStart = autoStart;
    }

    public int getIntervalSeconds() {
        return intervalSeconds;
    }

    public void setIntervalSeconds(int intervalSeconds) {
        if (intervalSeconds > 0) {
            this.intervalSeconds = intervalSeconds;
        }
    }

    public Duration getHouseRefreshInterval() {
        return houseRefreshInterval;
    }

    public void setHouseRefreshInterval(Duration houseRefreshInterval) {
        if (houseRefreshInterval != null && !houseRefreshInterval.isNegative() && !houseRefreshInterval.isZero()) {
            this.houseRefreshInterval = houseRefreshInterval;
        }
    }

    public double getDefaultLatitude() {
        return defaultLatitude;
    }

    public void setDefaultLatitude(double defaultLatitude) {
        if (!Double.isNaN(defaultLatitude) && defaultLatitude >= -90.0 && defaultLatitude <= 90.0) {
            this.defaultLatitude = defaultLatitude;
        }
    }

    public double getDefaultLongitude() {
        return defaultLongitude;
    }

    public void setDefaultLongitude(double defaultLongitude) {
        if (!Double.isNaN(defaultLongitude) && defaultLongitude >= -180.0 && defaultLongitude <= 180.0) {
            this.defaultLongitude = defaultLongitude;
        }
    }
}

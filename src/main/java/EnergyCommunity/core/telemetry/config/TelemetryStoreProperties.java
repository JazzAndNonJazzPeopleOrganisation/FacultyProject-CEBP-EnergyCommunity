package EnergyCommunity.core.telemetry.config;

import EnergyCommunity.core.telemetry.repository.impl.TelemetryRedisKeys;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Externalized configuration properties for the Telemetry secondary read store
 * (Redis primary projection + time-series cache with automatic in-memory fallback).
 */
@ConfigurationProperties(prefix = "energy.telemetry.store")
public class TelemetryStoreProperties {

    private String keyPrefix = TelemetryRedisKeys.DEFAULT_PREFIX;
    private Duration forecastTtl = Duration.ofMinutes(15);
    private Duration timeSeriesRetention = Duration.ofHours(48);
    private int inMemoryMaxSamplesPerHouse = 20_000;
    private boolean inMemoryFallbackEnabled = true;

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        if (keyPrefix != null && !keyPrefix.isBlank()) {
            this.keyPrefix = keyPrefix.trim();
        }
    }

    public Duration getForecastTtl() {
        return forecastTtl;
    }

    public void setForecastTtl(Duration forecastTtl) {
        if (forecastTtl != null && !forecastTtl.isNegative() && !forecastTtl.isZero()) {
            this.forecastTtl = forecastTtl;
        }
    }

    public Duration getTimeSeriesRetention() {
        return timeSeriesRetention;
    }

    public void setTimeSeriesRetention(Duration timeSeriesRetention) {
        if (timeSeriesRetention != null && !timeSeriesRetention.isNegative() && !timeSeriesRetention.isZero()) {
            this.timeSeriesRetention = timeSeriesRetention;
        }
    }

    public int getInMemoryMaxSamplesPerHouse() {
        return inMemoryMaxSamplesPerHouse;
    }

    public void setInMemoryMaxSamplesPerHouse(int inMemoryMaxSamplesPerHouse) {
        if (inMemoryMaxSamplesPerHouse > 0) {
            this.inMemoryMaxSamplesPerHouse = inMemoryMaxSamplesPerHouse;
        }
    }

    public boolean isInMemoryFallbackEnabled() {
        return inMemoryFallbackEnabled;
    }

    public void setInMemoryFallbackEnabled(boolean inMemoryFallbackEnabled) {
        this.inMemoryFallbackEnabled = inMemoryFallbackEnabled;
    }
}

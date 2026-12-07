package EnergyCommunity.core.telemetry.repository.impl;

import java.util.Locale;

/**
 * Centralizes Redis key naming conventions for telemetry read projections,
 * EV proximity overrides, 24-hour forecast caches, and rolling time-series samples.
 */
public final class TelemetryRedisKeys {

    public static final String DEFAULT_PREFIX = "energy:telemetry";

    private final String prefix;

    public TelemetryRedisKeys() {
        this(DEFAULT_PREFIX);
    }

    public TelemetryRedisKeys(String prefix) {
        this.prefix = (prefix == null || prefix.isBlank()) ? DEFAULT_PREFIX : prefix.trim();
    }

    public String houseStatusKey(Long houseId) {
        return prefix + ":house:status:" + houseId;
    }

    public String houseIndexKey() {
        return prefix + ":house:ids";
    }

    public String userHouseKey(Long userId) {
        return prefix + ":user:house:" + userId;
    }

    public String evProximityKey(Long houseId) {
        return prefix + ":house:ev:" + houseId;
    }

    public String forecastCacheKey(Double latitude, Double longitude) {
        return String.format(Locale.ROOT, "%s:forecast:%.4f:%.4f", prefix, latitude, longitude);
    }

    public String timeSeriesKey(Long houseId) {
        return prefix + ":samples:" + houseId;
    }
}

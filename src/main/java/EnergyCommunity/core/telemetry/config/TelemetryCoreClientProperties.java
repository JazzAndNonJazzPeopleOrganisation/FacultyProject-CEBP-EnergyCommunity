package EnergyCommunity.core.telemetry.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Externalized configuration options for querying household hardware metadata
 * from Core Energy Service over HTTP.
 */
@ConfigurationProperties(prefix = "energy.telemetry.core")
public class TelemetryCoreClientProperties {

    private String baseUrl = "http://localhost:8080";
    private Duration requestTimeout = Duration.ofSeconds(5);
    private Duration cacheTtl = Duration.ofSeconds(30);
    private boolean demoFallbackEnabled = true;

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        if (baseUrl != null && !baseUrl.isBlank()) {
            this.baseUrl = trimTrailingSlash(baseUrl.trim());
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

    public Duration getCacheTtl() {
        return cacheTtl;
    }

    public void setCacheTtl(Duration cacheTtl) {
        if (cacheTtl != null && !cacheTtl.isNegative()) {
            this.cacheTtl = cacheTtl;
        }
    }

    public boolean isDemoFallbackEnabled() {
        return demoFallbackEnabled;
    }

    public void setDemoFallbackEnabled(boolean demoFallbackEnabled) {
        this.demoFallbackEnabled = demoFallbackEnabled;
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}

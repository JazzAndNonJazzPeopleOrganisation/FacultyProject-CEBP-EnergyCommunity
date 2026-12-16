package EnergyCommunity.core.telemetry.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;

/**
 * Externalized HTTP/CORS configuration properties for the standalone Telemetry REST API.
 */
@ConfigurationProperties(prefix = "energy.telemetry.web")
public class TelemetryWebProperties {

    private String[] corsAllowedOrigins = new String[]{"*"};

    public String[] getCorsAllowedOrigins() {
        return corsAllowedOrigins;
    }

    public void setCorsAllowedOrigins(String[] corsAllowedOrigins) {
        if (corsAllowedOrigins != null && corsAllowedOrigins.length > 0) {
            String[] cleaned = Arrays.stream(corsAllowedOrigins)
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .toArray(String[]::new);
            if (cleaned.length > 0) {
                this.corsAllowedOrigins = cleaned;
            }
        }
    }
}

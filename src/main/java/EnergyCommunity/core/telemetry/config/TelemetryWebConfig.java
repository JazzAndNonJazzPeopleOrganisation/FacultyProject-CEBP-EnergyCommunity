package EnergyCommunity.core.telemetry.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;

/**
 * Configures CORS for the standalone Telemetry REST API so Expo Web / mobile clients
 * running on a separate origin can query {@code /api/v1/telemetry/**}.
 */
@Configuration
@Profile("telemetry")
public class TelemetryWebConfig implements WebMvcConfigurer {

    private final TelemetryWebProperties webProperties;

    public TelemetryWebConfig(TelemetryWebProperties webProperties) {
        this.webProperties = (webProperties != null) ? webProperties : new TelemetryWebProperties();
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] origins = webProperties.getCorsAllowedOrigins();
        var registration = registry.addMapping("/api/v1/telemetry/**")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*");

        boolean hasWildcard = Arrays.stream(origins).anyMatch("*"::equals);
        if (hasWildcard) {
            registration.allowedOriginPatterns("*");
        } else {
            registration.allowedOrigins(origins);
        }
    }
}

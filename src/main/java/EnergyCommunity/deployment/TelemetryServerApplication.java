package EnergyCommunity.deployment;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Profile;

/**
 * Standalone Spring Boot entry point for the Telemetry &amp; Optimization Service.
 * Boots under the {@code telemetry} profile on port {@code 8091} by default,
 * isolated from Core Energy Service's PostgreSQL persistence layer.
 */
@Profile("telemetry")
@SpringBootConfiguration
@EnableAutoConfiguration
@ComponentScan(basePackages = {
        "EnergyCommunity.core.telemetry",
        "EnergyCommunity.messageBroker",
        "EnergyCommunity.deployment"
})
@OpenAPIDefinition(
        info = @Info(
                title = "Telemetry & Optimization Service API",
                version = "1.0",
                description = "Standalone streaming telemetry, 24-hour forecast, EV proximity override, and simulation endpoints."
        )
)
public class TelemetryServerApplication {

    public static void main(String[] args) {
        new SpringApplicationBuilder(TelemetryServerApplication.class)
                .profiles("telemetry")
                .run(args);
    }
}

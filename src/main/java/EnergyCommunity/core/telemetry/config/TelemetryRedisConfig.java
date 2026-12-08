package EnergyCommunity.core.telemetry.config;

import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.TelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.repository.impl.InMemoryTelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.impl.InMemoryTelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.repository.impl.RedisTelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.impl.RedisTelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.repository.impl.SpringTelemetryRedisClient;
import EnergyCommunity.core.telemetry.repository.impl.TelemetryRedisClient;
import EnergyCommunity.core.telemetry.repository.impl.TelemetryRedisKeys;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;

/**
 * Spring configuration wiring Redis-backed secondary read projection and rolling
 * time-series repositories under the {@code telemetry} profile.
 */
@Configuration
@Profile("telemetry")
@EnableConfigurationProperties(TelemetryStoreProperties.class)
public class TelemetryRedisConfig {

    @Bean
    public TelemetryRedisKeys telemetryRedisKeys(TelemetryStoreProperties properties) {
        return new TelemetryRedisKeys(properties.getKeyPrefix());
    }

    @Bean
    public TelemetryRedisClient telemetryRedisClient(StringRedisTemplate redisTemplate) {
        return new SpringTelemetryRedisClient(redisTemplate);
    }

    @Bean
    @Primary
    public TelemetryProjectionRepository telemetryProjectionRepository(
            TelemetryRedisClient redisClient,
            TelemetryRedisKeys keys,
            TelemetryStoreProperties properties) {
        InMemoryTelemetryProjectionRepository fallback = new InMemoryTelemetryProjectionRepository(
                properties.getForecastTtl(),
                Clock.systemUTC()
        );
        return new RedisTelemetryProjectionRepository(
                redisClient,
                keys,
                properties.getForecastTtl(),
                fallback,
                properties.isInMemoryFallbackEnabled()
        );
    }

    @Bean
    @Primary
    public TelemetryTimeSeriesRepository telemetryTimeSeriesRepository(
            TelemetryRedisClient redisClient,
            TelemetryRedisKeys keys,
            TelemetryStoreProperties properties) {
        InMemoryTelemetryTimeSeriesRepository fallback = new InMemoryTelemetryTimeSeriesRepository(
                properties.getTimeSeriesRetention(),
                properties.getInMemoryMaxSamplesPerHouse()
        );
        return new RedisTelemetryTimeSeriesRepository(
                redisClient,
                keys,
                properties.getTimeSeriesRetention(),
                fallback,
                properties.isInMemoryFallbackEnabled()
        );
    }
}

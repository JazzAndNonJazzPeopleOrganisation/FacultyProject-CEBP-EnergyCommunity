package EnergyCommunity.core.telemetry.repository.impl;

import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;

/**
 * Production {@link TelemetryRedisClient} backed by Spring Data Redis {@link StringRedisTemplate}.
 */
public class SpringTelemetryRedisClient implements TelemetryRedisClient {

    private final StringRedisTemplate redisTemplate;

    public SpringTelemetryRedisClient(StringRedisTemplate redisTemplate) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate must not be null");
    }

    @Override
    public boolean ping() {
        RedisConnectionFactory factory = redisTemplate.getConnectionFactory();
        if (factory == null) {
            return false;
        }
        try (RedisConnection connection = factory.getConnection()) {
            String pong = connection.ping();
            return pong != null && !pong.isBlank();
        }
    }

    @Override
    public String get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    @Override
    public void set(String key, String value) {
        redisTemplate.opsForValue().set(key, value);
    }

    @Override
    public void setWithTtl(String key, String value, Duration ttl) {
        redisTemplate.opsForValue().set(key, value, ttl);
    }

    @Override
    public void setAdd(String key, String member) {
        redisTemplate.opsForSet().add(key, member);
    }

    @Override
    public Set<String> setMembers(String key) {
        Set<String> members = redisTemplate.opsForSet().members(key);
        return members != null ? members : Set.of();
    }

    @Override
    public void zSetAdd(String key, String member, double score) {
        redisTemplate.opsForZSet().add(key, member, score);
    }

    @Override
    public Set<String> zSetRangeByScore(String key, double minScore, double maxScore) {
        Set<String> entries = redisTemplate.opsForZSet().rangeByScore(key, minScore, maxScore);
        return entries != null ? entries : Set.of();
    }

    @Override
    public void zSetRemoveRangeByScore(String key, double minScore, double maxScore) {
        redisTemplate.opsForZSet().removeRangeByScore(key, minScore, maxScore);
    }
}

package EnergyCommunity.core.telemetry.repository.impl;

import java.time.Duration;
import java.util.Set;

/**
 * Focused Redis command abstraction adhering to the Interface Segregation and
 * Dependency Inversion principles, decoupling telemetry repositories from
 * framework-heavy template classes.
 */
public interface TelemetryRedisClient {

    boolean ping();

    String get(String key);

    void set(String key, String value);

    void setWithTtl(String key, String value, Duration ttl);

    void setAdd(String key, String member);

    Set<String> setMembers(String key);

    void zSetAdd(String key, String member, double score);

    Set<String> zSetRangeByScore(String key, double minScore, double maxScore);

    void zSetRemoveRangeByScore(String key, double minScore, double maxScore);
}

package rw.ragis.platform.internal;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import rw.ragis.shared.Hashing;
import rw.ragis.shared.ratelimit.RateLimitProperties;
import rw.ragis.shared.ratelimit.RateLimitUnavailableException;
import rw.ragis.shared.ratelimit.RateLimitedException;
import rw.ragis.shared.ratelimit.RateLimiter;

/**
 * Fixed-window counter in Redis: one atomic script increments the counter and starts its expiry on
 * the first hit, so concurrent requests on several application instances share one count. Keys
 * hold only a SHA-256 of the subject, never the user or facility identifier itself.
 */
@Component
class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> COUNT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then redis.call('PEXPIRE', KEYS[1], ARGV[1]); ttl = tonumber(ARGV[1]) end
            return {count, ttl}
            """, List.class);

    private final StringRedisTemplate redis;
    private final RateLimitProperties properties;

    RedisRateLimiter(StringRedisTemplate redis, RateLimitProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public void acquire(String policy, String subjectKey) {
        RateLimitProperties.Policy rule = properties.policies().get(policy);
        if (rule == null) {
            throw new IllegalStateException("Unknown rate-limit policy: " + policy);
        }
        if (!properties.enabled()) {
            return;
        }
        String key = "ragis:rl:" + policy + ":" + Hashing.sha256Hex(subjectKey);
        List<?> result;
        try {
            result = redis.execute(COUNT, List.of(key), String.valueOf(rule.window().toMillis()));
        } catch (RuntimeException e) {
            if (properties.failOpen()) {
                log.warn("Rate limiter unavailable, allowing request (policy={}, error={})", policy,
                        e.getClass().getSimpleName());
                return;
            }
            log.error("Rate limiter unavailable, refusing request (policy={}, error={})", policy,
                    e.getClass().getSimpleName());
            throw new RateLimitUnavailableException();
        }
        long count = ((Number) result.get(0)).longValue();
        long ttlMillis = ((Number) result.get(1)).longValue();
        if (count > rule.limit()) {
            throw new RateLimitedException(policy, (ttlMillis + 999) / 1000);
        }
    }
}

package rw.ragis.platform.internal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import rw.ragis.shared.ratelimit.RateLimitProperties;
import rw.ragis.shared.ratelimit.RateLimitUnavailableException;
import rw.ragis.shared.ratelimit.RateLimitedException;

class RedisRateLimiterTest {

    private static final Map<String, RateLimitProperties.Policy> POLICIES =
            Map.of("p", new RateLimitProperties.Policy(3, Duration.ofMinutes(10)));

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    private void redisReturns(long count, long ttlMillis) {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(List.of(count, ttlMillis));
    }

    @SuppressWarnings("unchecked")
    private void redisFails() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new RedisConnectionFailureException("down"));
    }

    @Test
    void allowsUpToTheLimitAndReportsTheRemainingWindow() {
        RedisRateLimiter limiter = new RedisRateLimiter(redis, new RateLimitProperties(true, true, POLICIES));
        redisReturns(3, 1_000);
        assertThatCode(() -> limiter.acquire("p", "user|facility")).doesNotThrowAnyException();
        redisReturns(4, 125_500);
        assertThatThrownBy(() -> limiter.acquire("p", "user|facility"))
                .isInstanceOfSatisfying(RateLimitedException.class, e -> {
                    org.assertj.core.api.Assertions.assertThat(e.retryAfterSeconds()).isEqualTo(126);
                    org.assertj.core.api.Assertions.assertThat(e.getMessage()).contains("3 minute(s)");
                });
    }

    @Test
    void redisOutageFailsOpenOrClosedAsConfigured() {
        redisFails();
        assertThatCode(() -> new RedisRateLimiter(redis, new RateLimitProperties(true, true, POLICIES)).acquire("p", "k"))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> new RedisRateLimiter(redis, new RateLimitProperties(true, false, POLICIES)).acquire("p", "k"))
                .isInstanceOf(RateLimitUnavailableException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void disabledSkipsRedisButUnknownPoliciesAreProgrammingErrors() {
        RedisRateLimiter disabled = new RedisRateLimiter(redis, new RateLimitProperties(false, true, POLICIES));
        disabled.acquire("p", "k");
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any(Object[].class));
        assertThatThrownBy(() -> disabled.acquire("missing", "k")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void invalidPoliciesAreRejectedAtStartup() {
        assertThatThrownBy(() -> new RateLimitProperties(true, true,
                Map.of("bad", new RateLimitProperties.Policy(0, Duration.ofMinutes(1)))))
                .isInstanceOf(IllegalStateException.class);
    }
}

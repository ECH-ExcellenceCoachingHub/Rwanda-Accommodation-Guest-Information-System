package rw.ragis.shared.ratelimit;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Rate-limit policies, e.g. {@code ragis.rate-limit.policies.guest-lookup.limit=300} with
 * {@code window=PT1H}.
 *
 * @param enabled  switches all limits off (for load tests only)
 * @param failOpen when Redis is unreachable: {@code true} lets requests through (and logs), so a
 *                 cache outage does not stop reception desks; {@code false} refuses them
 */
@ConfigurationProperties("ragis.rate-limit")
public record RateLimitProperties(Boolean enabled, Boolean failOpen, Map<String, Policy> policies) {

    public RateLimitProperties {
        enabled = enabled == null || enabled;
        failOpen = failOpen == null || failOpen;
        policies = policies == null ? Map.of() : Map.copyOf(policies);
        policies.forEach((name, p) -> {
            if (p == null || p.limit() < 1 || p.window() == null || p.window().toSeconds() < 1) {
                throw new IllegalStateException("Rate-limit policy '" + name + "' needs limit >= 1 and window >= 1s");
            }
        });
    }

    public record Policy(int limit, Duration window) {
    }
}

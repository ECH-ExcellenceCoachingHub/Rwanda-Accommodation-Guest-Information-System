package rw.ragis.shared.ratelimit;

import org.springframework.http.HttpStatus;
import rw.ragis.shared.error.RagisException;

/** Too many attempts in the current window; the client may retry after {@link #retryAfterSeconds()}. */
public class RateLimitedException extends RagisException {

    private final long retryAfterSeconds;
    private final String policy;

    public RateLimitedException(String policy, long retryAfterSeconds) {
        super("request.rate-limited", "Too many requests of this kind. Try again in "
                + Math.max(1, (retryAfterSeconds + 59) / 60) + " minute(s).");
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
        this.policy = policy;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }

    /** Policy name, safe to log (contains no identifiers). */
    public String policy() {
        return policy;
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.TOO_MANY_REQUESTS;
    }
}

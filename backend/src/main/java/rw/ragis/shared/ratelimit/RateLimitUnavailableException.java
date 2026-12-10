package rw.ragis.shared.ratelimit;

import org.springframework.http.HttpStatus;
import rw.ragis.shared.error.RagisException;

/** The rate limiter could not be consulted and the deployment is configured to fail closed. */
public class RateLimitUnavailableException extends RagisException {

    public RateLimitUnavailableException() {
        super("request.temporarily-unavailable", "This operation is temporarily unavailable. Try again shortly.");
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.SERVICE_UNAVAILABLE;
    }
}

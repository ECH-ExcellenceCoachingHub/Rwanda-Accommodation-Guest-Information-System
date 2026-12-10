package rw.ragis.shared.error;

import org.springframework.http.HttpStatus;

/**
 * The caller can see the resource but is not permitted to perform the requested action on it
 * (attribute-based denial, e.g. a receptionist trying to change facility staff).
 */
public class ForbiddenException extends RagisException {

    public ForbiddenException(String code, String message) {
        super(code, message);
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.FORBIDDEN;
    }
}

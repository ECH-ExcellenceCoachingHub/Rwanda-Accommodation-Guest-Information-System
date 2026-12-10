package rw.ragis.shared.error;

import org.springframework.http.HttpStatus;

/** The request conflicts with the current state (duplicates, stale versions). */
public class ConflictException extends RagisException {

    public ConflictException(String code, String message) {
        super(code, message);
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.CONFLICT;
    }
}

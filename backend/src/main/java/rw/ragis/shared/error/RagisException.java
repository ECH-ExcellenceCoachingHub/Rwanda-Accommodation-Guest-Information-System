package rw.ragis.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Base type for expected, client-facing failures. The message is safe to show to API clients and
 * must never contain personal data or identifiers.
 */
public abstract class RagisException extends RuntimeException {

    private final String code;

    protected RagisException(String code, String message) {
        super(message);
        this.code = code;
    }

    /** Stable machine-readable code, e.g. {@code facility.invalid-transition}. */
    public String code() {
        return code;
    }

    public abstract HttpStatus status();
}

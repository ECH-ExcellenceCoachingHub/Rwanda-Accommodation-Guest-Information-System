package rw.ragis.shared.error;

/**
 * A domain validation failure tied to one request field (HTTP 422). Rendered with the same
 * {@code errors: [{field, message}]} shape as bean-validation failures so clients can show it next
 * to the input. The message must never echo the submitted value.
 */
public class FieldValidationException extends BusinessRuleException {

    private final String field;

    public FieldValidationException(String field, String message) {
        super("request.field-invalid", message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}

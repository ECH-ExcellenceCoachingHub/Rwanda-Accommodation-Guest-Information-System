package rw.ragis.audit;

/** Records security-relevant events (authentication failures, access denials) for monitoring. */
public interface SecurityEventRecorder {

    enum Type { AUTHENTICATION_FAILED, ACCESS_DENIED, SCOPE_VIOLATION, CONFIGURATION_WARNING, RATE_LIMITED }

    enum Severity { LOW, MEDIUM, HIGH }

    /** Always persisted in its own transaction. {@code detail} must not contain personal data. */
    void record(Type type, Severity severity, String detail);
}

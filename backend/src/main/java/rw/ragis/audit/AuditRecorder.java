package rw.ragis.audit;

/**
 * Records audit events. The actor, client address and correlation id are captured automatically
 * from the current request.
 */
public interface AuditRecorder {

    /**
     * Records within the caller's transaction (required): the audit row commits or rolls back
     * together with the business change, so the log never claims an action that did not happen
     * and no committed change is left unaudited.
     */
    void record(AuditEntry entry);

    /**
     * Records in a separate transaction - for denials and failures, which must be kept even though
     * the surrounding work is rolled back.
     */
    void recordIndependently(AuditEntry entry);
}

package rw.ragis.integration.internal;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.shared.Hashing;
import rw.ragis.shared.Ids;
import rw.ragis.shared.web.RequestCorrelation;

/**
 * Operational log of external calls. The request subject (e.g. a TIN, which may identify a sole
 * proprietor) is stored only as a SHA-256 reference so calls can be correlated without disclosure.
 */
@Component
class IntegrationLog {

    private final JdbcClient jdbc;

    IntegrationLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String provider, String mode, String operation, String outcome, long durationMs,
                String subjectReference, String errorType) {
        jdbc.sql("""
                INSERT INTO integration.integration_logs (id, occurred_at, provider, mode, operation, outcome,
                    duration_ms, subject_ref_hash, error_type, correlation_id)
                VALUES (:id, now(), :provider, :mode, :operation, :outcome, :duration, :ref, :error, :correlation)
                """)
                .param("id", Ids.newId())
                .param("provider", provider)
                .param("mode", mode)
                .param("operation", operation)
                .param("outcome", outcome)
                .param("duration", durationMs)
                .param("ref", subjectReference == null ? null : Hashing.sha256Hex(subjectReference))
                .param("error", errorType)
                .param("correlation", RequestCorrelation.current())
                .update();
    }
}

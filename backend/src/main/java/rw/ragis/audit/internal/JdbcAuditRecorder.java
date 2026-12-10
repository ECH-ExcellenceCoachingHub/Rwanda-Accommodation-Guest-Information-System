package rw.ragis.audit.internal;

import java.time.Instant;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.shared.Hashing;
import rw.ragis.shared.Ids;
import rw.ragis.shared.web.RequestCorrelation;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes audit rows with plain SQL (append-only table; the application role holds INSERT/SELECT
 * only, and database triggers reject UPDATE/DELETE/TRUNCATE for every role).
 *
 * <p>Each row carries a SHA-256 hash of its canonical content for row-level integrity checks.
 * Cross-row tamper evidence (hash-chain sealing with external anchoring) is tracked in TASKS.md.
 */
@Service
class JdbcAuditRecorder implements AuditRecorder {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcAuditRecorder(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditEntry entry) {
        insert(entry);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIndependently(AuditEntry entry) {
        insert(entry);
    }

    private void insert(AuditEntry entry) {
        RequestActor actor = RequestActor.current();
        UUID id = Ids.newId();
        Instant now = Instant.now();
        String details = json.writeValueAsString(new TreeMap<>(entry.details()));
        String correlation = RequestActor.truncate(RequestCorrelation.current(), 64);
        String canonical = String.join("|", id.toString(), now.toString(), nz(actor.subject()),
                nz(actor.institution()), entry.action(), entry.resourceType(), nz(entry.resourceId()),
                entry.facilityId() == null ? "" : entry.facilityId().toString(), entry.outcome().name(),
                nz(correlation), details);
        jdbc.sql("""
                INSERT INTO audit.audit_logs (id, occurred_at, actor_subject, actor_username, actor_institution,
                    actor_roles, action, resource_type, resource_id, facility_id, outcome, correlation_id,
                    client_ip, request_path, details, entry_hash)
                VALUES (:id, :occurredAt, :subject, :username, :institution, :roles, :action, :resourceType,
                    :resourceId, :facilityId, :outcome, :correlation, :clientIp, :path, CAST(:details AS jsonb), :hash)
                """)
                .param("id", id)
                .param("occurredAt", java.sql.Timestamp.from(now))
                .param("subject", actor.subject())
                .param("username", actor.username())
                .param("institution", actor.institution())
                .param("roles", actor.roles())
                .param("action", entry.action())
                .param("resourceType", entry.resourceType())
                .param("resourceId", RequestActor.truncate(entry.resourceId(), 64))
                .param("facilityId", entry.facilityId())
                .param("outcome", entry.outcome().name())
                .param("correlation", correlation)
                .param("clientIp", actor.clientIp())
                .param("path", actor.requestPath())
                .param("details", details)
                .param("hash", Hashing.sha256Hex(canonical))
                .update();
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }
}

package rw.ragis.audit.internal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.shared.web.PageResponse;

/** Read access to the audit log for security auditors. Queries are themselves audited. */
@RestController
@RequestMapping("/api/v1/audit")
@Tag(name = "Audit")
class AuditQueryController {

    private static final int MAX_PAGE_SIZE = 100;

    private final JdbcClient jdbc;
    private final AuditRecorder audit;

    AuditQueryController(JdbcClient jdbc, AuditRecorder audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    record AuditLogView(UUID id, long sequence, Instant occurredAt, String actorSubject, String actorUsername,
                        String actorInstitution, String actorRoles, String action, String resourceType,
                        String resourceId, UUID facilityId, String outcome, String correlationId,
                        String requestPath, String entryHash) {
    }

    @GetMapping("/logs")
    @PreAuthorize("hasRole('SECURITY_AUDITOR')")
    @Transactional
    @Operation(summary = "Search the audit log (newest first)")
    public PageResponse<AuditLogView> search(@RequestParam(required = false) String action,
                                             @RequestParam(required = false) String resourceType,
                                             @RequestParam(required = false) String resourceId,
                                             @RequestParam(required = false) String actorSubject,
                                             @RequestParam(required = false) String outcome,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        int pageSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        int pageNumber = Math.max(page, 0);
        List<String> where = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        addFilter(where, params, "action", action);
        addFilter(where, params, "resource_type", resourceType);
        addFilter(where, params, "resource_id", resourceId);
        addFilter(where, params, "actor_subject", actorSubject);
        addFilter(where, params, "outcome", outcome);
        if (from != null) {
            where.add("occurred_at >= :from");
            params.put("from", java.sql.Timestamp.from(from));
        }
        if (to != null) {
            where.add("occurred_at < :to");
            params.put("to", java.sql.Timestamp.from(to));
        }
        String whereSql = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);

        long total = jdbc.sql("SELECT count(*) FROM audit.audit_logs" + whereSql).params(params)
                .query(Long.class).single();
        List<AuditLogView> items = jdbc.sql("""
                        SELECT id, seq, occurred_at, actor_subject, actor_username, actor_institution, actor_roles,
                               action, resource_type, resource_id, facility_id, outcome, correlation_id,
                               request_path, entry_hash
                        FROM audit.audit_logs""" + whereSql + " ORDER BY seq DESC LIMIT :limit OFFSET :offset")
                .params(params)
                .param("limit", pageSize)
                .param("offset", (long) pageNumber * pageSize)
                .query((rs, n) -> new AuditLogView(rs.getObject("id", UUID.class), rs.getLong("seq"),
                        rs.getTimestamp("occurred_at").toInstant(), rs.getString("actor_subject"),
                        rs.getString("actor_username"), rs.getString("actor_institution"),
                        rs.getString("actor_roles"), rs.getString("action"), rs.getString("resource_type"),
                        rs.getString("resource_id"), rs.getObject("facility_id", UUID.class),
                        rs.getString("outcome"), rs.getString("correlation_id"), rs.getString("request_path"),
                        rs.getString("entry_hash")))
                .list();

        audit.record(AuditEntry.success("AUDIT_LOG_QUERIED", "AUDIT_LOG", null, null,
                Map.of("filters", params.keySet().stream().sorted().toList(), "resultCount", items.size())));
        int totalPages = (int) Math.ceil((double) total / pageSize);
        return new PageResponse<>(items, pageNumber, pageSize, total, totalPages);
    }

    private static void addFilter(List<String> where, Map<String, Object> params, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.add(column + " = :" + column);
            params.put(column, value.trim());
        }
    }
}

package rw.ragis.audit.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.audit.SecurityEventRecorder;
import rw.ragis.shared.Ids;
import rw.ragis.shared.web.RequestCorrelation;

@Service
class JdbcSecurityEventRecorder implements SecurityEventRecorder {

    private static final Logger log = LoggerFactory.getLogger("ragis.security-events");

    private final JdbcClient jdbc;

    JdbcSecurityEventRecorder(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Type type, Severity severity, String detail) {
        RequestActor actor = RequestActor.current();
        String safeDetail = RequestActor.truncate(detail, 500);
        // Structured log line for the central SIEM pipeline (no personal data).
        log.warn("security_event type={} severity={} path={} correlationId={}", type, severity,
                actor.requestPath(), RequestCorrelation.current());
        jdbc.sql("""
                INSERT INTO security.security_events (id, occurred_at, event_type, severity, actor_subject,
                    actor_institution, client_ip, request_path, correlation_id, detail)
                VALUES (:id, now(), :type, :severity, :subject, :institution, :ip, :path, :correlation, :detail)
                """)
                .param("id", Ids.newId())
                .param("type", type.name())
                .param("severity", severity.name())
                .param("subject", actor.subject())
                .param("institution", actor.institution())
                .param("ip", actor.clientIp())
                .param("path", actor.requestPath())
                .param("correlation", RequestActor.truncate(RequestCorrelation.current(), 64))
                .param("detail", safeDetail)
                .update();
    }
}

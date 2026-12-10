package rw.ragis.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import rw.ragis.IntegrationTestBase;

/** The audit trail must resist modification by the application role and by the schema owner. */
class AuditImmutabilityIT extends IntegrationTestBase {

    @Autowired
    AuditRecorder recorder;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    JdbcClient appJdbc;

    @BeforeEach
    void writeOneEntry() {
        tx.executeWithoutResult(s -> recorder.record(AuditEntry.success("TEST_ACTION", "TEST", "r1", null,
                Map.of("k", "v"))));
    }

    @Test
    void recordRequiresAnEnclosingTransaction() {
        assertThatThrownBy(() -> recorder.record(AuditEntry.success("TEST_ACTION", "TEST", "r2", null, Map.of())))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }

    @Test
    void applicationRoleCannotUpdateOrDelete() {
        assertThatThrownBy(() -> appJdbc.sql("UPDATE audit.audit_logs SET action = 'TAMPERED'").update())
                .rootCause().hasMessageContaining("permission denied");
        assertThatThrownBy(() -> appJdbc.sql("DELETE FROM audit.audit_logs").update())
                .rootCause().hasMessageContaining("permission denied");
    }

    @Test
    void ownerIsBlockedByTriggers() throws SQLException {
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement st = c.createStatement()) {
            assertThatThrownBy(() -> st.executeUpdate("UPDATE audit.audit_logs SET action = 'TAMPERED'"))
                    .hasMessageContaining("append-only");
            assertThatThrownBy(() -> st.executeUpdate("DELETE FROM audit.audit_logs"))
                    .hasMessageContaining("append-only");
            assertThatThrownBy(() -> st.executeUpdate("TRUNCATE audit.audit_logs"))
                    .hasMessageContaining("append-only");
        }
        Long tampered = appJdbc.sql("SELECT count(*) FROM audit.audit_logs WHERE action = 'TAMPERED'")
                .query(Long.class).single();
        assertThat(tampered).isZero();
    }
}

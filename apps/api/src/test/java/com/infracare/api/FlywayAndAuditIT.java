package com.infracare.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.security.domain.UserService;
import com.infracare.contracts.ActorType;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class FlywayAndAuditIT {

    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17.12-alpine");

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AuditService auditService;
    @Autowired private UserService userService;

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("infracare.seed.admin-password", () -> "TestAdminPass123!");
        registry.add("infracare.seed.lead-password", () -> "TestLeadPass123!");
        registry.add("infracare.seed.engineer-password", () -> "TestEngPass123!");
        registry.add("infracare.seed.viewer-password", () -> "TestViewPass123!");
        registry.add("infracare.webhook.password", () -> "TestWebhook123!");
    }

    @Test
    void flywayMigratesAndSeedsAndAuditIsImmutableAndHashChained() {
        Integer customers =
                jdbcTemplate.queryForObject("SELECT count(*) FROM customer", Integer.class);
        assertThat(customers).isEqualTo(3);

        auditService.record(
                ActorType.SYSTEM,
                "it-test",
                "TEST_EVENT",
                "SYSTEM",
                "1",
                null,
                Map.of("key", "value"));

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "UPDATE audit_event SET event_type = 'TAMPERED' WHERE event_type = 'TEST_EVENT'"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "DELETE FROM audit_event WHERE event_type = 'TEST_EVENT'"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");

        AuditService.AuditVerificationResult verify = auditService.verifyChain();
        assertThat(verify.valid()).isTrue();
        assertThat(verify.totalEvents()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void loginLockoutAfterFiveFailedAttempts() {
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> userService.authenticate("e.eng", "wrong-password"))
                    .isInstanceOf(DomainException.class)
                    .extracting(e -> ((DomainException) e).getCode())
                    .isEqualTo("INVALID_CREDENTIALS");
        }
        assertThatThrownBy(() -> userService.authenticate("e.eng", "wrong-password"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("ACCOUNT_LOCKED");
    }

    @Test
    void workerRoleCannotReadAppUserTable() throws Exception {
        jdbcTemplate.execute(
                "DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'infracare_worker') THEN CREATE ROLE infracare_worker LOGIN PASSWORD 'workerpass'; END IF; END $$;");
        jdbcTemplate.execute("REVOKE ALL ON ALL TABLES IN SCHEMA public FROM infracare_worker;");
        jdbcTemplate.execute("GRANT SELECT ON TABLE service TO infracare_worker;");
        jdbcTemplate.execute("GRANT SELECT, UPDATE ON TABLE worker_task TO infracare_worker;");
        jdbcTemplate.execute("GRANT INSERT, SELECT ON TABLE audit_event TO infracare_worker;");

        try (Connection conn =
                        DriverManager.getConnection(
                                postgres.getJdbcUrl(), "infracare_worker", "workerpass");
                Statement stmt = conn.createStatement()) {
            assertThat(stmt.executeQuery("SELECT count(*) FROM service").next()).isTrue();
            assertThatThrownBy(() -> stmt.executeQuery("SELECT * FROM app_user"))
                    .hasMessageContaining("permission denied");
        }
    }
}

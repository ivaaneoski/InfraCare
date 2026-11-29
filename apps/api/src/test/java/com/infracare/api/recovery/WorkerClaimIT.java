package com.infracare.api.recovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.infracare.api.common.domain.DomainException;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.recovery.domain.RecoveryService;
import com.infracare.api.recovery.persistence.WorkerTaskEntity;
import com.infracare.api.security.domain.UserService;
import com.infracare.api.security.persistence.AppUserEntity;
import com.infracare.contracts.Priority;
import com.infracare.contracts.Severity;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class WorkerClaimIT {

    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17.12-alpine");

    @Autowired private RecoveryService recoveryService;
    @Autowired private IncidentService incidentService;
    @Autowired private InventoryService inventoryService;
    @Autowired private UserService userService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("infracare.seed.admin-password", () -> "TestAdminPass123!");
        registry.add("infracare.seed.lead-password", () -> "TestLeadPass123!");
        registry.add("infracare.seed.engineer-password", () -> "TestEngPass123!");
        registry.add("infracare.seed.viewer-password", () -> "TestViewPass123!");
        registry.add("infracare.webhook.password", () -> "TestWebhook123!");
    }

    @Test
    void concurrentSkipLockedClaimsEachTaskOnceAndEnforcesFourEyes() throws Exception {
        CustomerEntity northwind = inventoryService.findCustomerByKey("northwind").orElseThrow();
        ServiceEntity storefront =
                inventoryService
                        .findServiceByCustomerAndKey(northwind.getId(), "nw-storefront")
                        .orElseThrow();
        ServiceEntity ordersApi =
                inventoryService
                        .findServiceByCustomerAndKey(northwind.getId(), "nw-orders-api")
                        .orElseThrow();
        AppUserEntity engineer = userService.findByUsername("e.eng").orElseThrow();
        AppUserEntity lead = userService.findByUsername("e.lead").orElseThrow();

        IncidentEntity inc1 =
                incidentService.createManual(
                        northwind.getId(),
                        storefront.getId(),
                        "Claim race test 1",
                        "desc",
                        Severity.HIGH,
                        Priority.P2,
                        engineer.getUsername());
        incidentService.acknowledge(inc1.getId(), engineer.getId(), engineer.getUsername());

        IncidentEntity inc2 =
                incidentService.createManual(
                        northwind.getId(),
                        ordersApi.getId(),
                        "Claim race test 2",
                        "desc",
                        Severity.HIGH,
                        Priority.P2,
                        engineer.getUsername());
        incidentService.acknowledge(inc2.getId(), engineer.getId(), engineer.getUsername());

        WorkerTaskEntity task1 =
                recoveryService.requestRecovery(
                        inc1.getId(),
                        "restart-nginx-demo",
                        "Claim test",
                        engineer.getId(),
                        engineer.getUsername());
        assertThatThrownBy(
                        () ->
                                recoveryService.approveRecovery(
                                        task1.getId(), engineer.getId(), engineer.getUsername()))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("different user");

        WorkerTaskEntity approved1 =
                recoveryService.approveRecovery(task1.getId(), lead.getId(), lead.getUsername());

        WorkerTaskEntity task2 =
                recoveryService.requestRecovery(
                        inc2.getId(),
                        "restart-demo-api",
                        "Claim test 2",
                        engineer.getId(),
                        engineer.getUsername());
        WorkerTaskEntity approved2 =
                recoveryService.approveRecovery(task2.getId(), lead.getId(), lead.getUsername());

        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<UUID>> futures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            final String workerId = "worker-" + i;
            Callable<UUID> task =
                    () -> {
                        ready.countDown();
                        go.await();
                        Instant now = Instant.now();
                        List<UUID> claimed =
                                jdbcTemplate.query(
                                        """
                                        UPDATE worker_task
                                        SET status = 'RUNNING',
                                            claimed_at = ?,
                                            claimed_by = ?,
                                            started_at = ?,
                                            version = version + 1
                                        WHERE id = (
                                            SELECT id FROM worker_task
                                            WHERE status = 'APPROVED'
                                              AND (approval_expires_at IS NULL OR approval_expires_at > ?)
                                            ORDER BY requested_at ASC
                                            FOR UPDATE SKIP LOCKED
                                            LIMIT 1
                                        )
                                        RETURNING id
                                        """,
                                        (rs, rn) -> rs.getObject("id", UUID.class),
                                        Timestamp.from(now),
                                        workerId,
                                        Timestamp.from(now),
                                        Timestamp.from(now));
                        return claimed.isEmpty() ? null : claimed.get(0);
                    };
            futures.add(pool.submit(task));
        }
        ready.await();
        go.countDown();

        List<UUID> claimedIds = new ArrayList<>();
        for (Future<UUID> f : futures) {
            UUID id = f.get();
            if (id != null) {
                claimedIds.add(id);
            }
        }
        pool.shutdown();

        Set<UUID> uniqueClaimed = claimedIds.stream().collect(Collectors.toSet());
        assertThat(claimedIds).hasSize(uniqueClaimed.size());
        assertThat(uniqueClaimed).contains(approved1.getId(), approved2.getId());
    }
}

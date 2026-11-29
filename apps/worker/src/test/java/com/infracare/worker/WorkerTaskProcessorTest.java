package com.infracare.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.ObjectMapper;

class WorkerTaskProcessorTest {

    private JdbcTemplate jdbcTemplate;
    private FakeDockerGateway fakeDocker;
    private WorkerAuditLogger auditLogger;
    private WorkerTaskProcessor processor;
    private UUID serviceId;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        fakeDocker = new FakeDockerGateway();
        auditLogger = mock(WorkerAuditLogger.class);
        WorkerProperties props =
                new WorkerProperties(
                        true,
                        "../../deploy/recovery-actions.yml",
                        "tcp://socket-proxy:2375",
                        new WorkerProperties.RecoveryProperties(true),
                        new WorkerProperties.WorkerNodeProperties(3000, "worker-test"));
        WorkerCatalogueService catalogueService = new WorkerCatalogueService(props);
        catalogueService.init();

        serviceId = UUID.randomUUID();
        processor =
                new WorkerTaskProcessor(
                        jdbcTemplate,
                        fakeDocker,
                        catalogueService,
                        auditLogger,
                        props,
                        new ObjectMapper(),
                        Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC));
    }

    @SuppressWarnings("unchecked")
    private void stubServiceKey(String serviceKey) {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(serviceId)))
                .thenReturn(
                        List.of(
                                new WorkerTaskProcessor.ServiceInfo(
                                        serviceId, serviceKey, serviceKey)));
    }

    @Test
    void executesAllowlistedLabContainerRestart() {
        stubServiceKey("nw-storefront");
        fakeDocker.containers.put(
                "infracare-nw-storefront",
                new DockerGateway.ContainerSnapshot(
                        true, "cid-1", "exited", 137, false, 0, Map.of("infracare.lab", "true")));

        var task =
                new WorkerTaskProcessor.ClaimedTask(
                        UUID.randomUUID(),
                        "REC-0001",
                        "RECOVERY_ACTION",
                        UUID.randomUUID(),
                        serviceId,
                        "restart-nginx-demo",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        Instant.parse("2026-11-29T10:15:00Z"),
                        "corr-1");

        processor.executeClaimedTask(task);

        assertThat(fakeDocker.restarted).containsExactly("infracare-nw-storefront");
        verify(auditLogger)
                .record(
                        eq("WORKER_TASK_EXECUTED"),
                        eq("WORKER_TASK"),
                        anyString(),
                        any(),
                        eq("corr-1"),
                        any());
    }

    @Test
    void refusesContainerWithoutInfraCareLabLabel() {
        stubServiceKey("nw-storefront");
        fakeDocker.containers.put(
                "infracare-nw-storefront",
                new DockerGateway.ContainerSnapshot(
                        true, "cid-1", "running", 0, false, 0, Map.of()));

        var task =
                new WorkerTaskProcessor.ClaimedTask(
                        UUID.randomUUID(),
                        "REC-0002",
                        "RECOVERY_ACTION",
                        UUID.randomUUID(),
                        serviceId,
                        "restart-nginx-demo",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        Instant.parse("2026-11-29T10:15:00Z"),
                        "corr-2");

        processor.executeClaimedTask(task);

        assertThat(fakeDocker.restarted).isEmpty();
        verify(auditLogger)
                .record(
                        eq("WORKER_TASK_EXECUTION_FAILED"),
                        eq("WORKER_TASK"),
                        anyString(),
                        any(),
                        eq("corr-2"),
                        any());
    }

    @Test
    void refusesFourEyesViolationEvenIfTaskWasApprovedInDb() {
        stubServiceKey("nw-storefront");
        UUID sameUser = UUID.randomUUID();
        var task =
                new WorkerTaskProcessor.ClaimedTask(
                        UUID.randomUUID(),
                        "REC-0003",
                        "RECOVERY_ACTION",
                        UUID.randomUUID(),
                        serviceId,
                        "restart-nginx-demo",
                        sameUser,
                        sameUser,
                        Instant.parse("2026-11-29T10:15:00Z"),
                        "corr-3");

        processor.executeClaimedTask(task);

        assertThat(fakeDocker.restarted).isEmpty();
        verify(auditLogger)
                .record(
                        eq("WORKER_TASK_EXECUTION_FAILED"),
                        eq("WORKER_TASK"),
                        anyString(),
                        any(),
                        eq("corr-3"),
                        any());
    }

    @Test
    void refusesUnmappedServiceActionCombination() {
        stubServiceKey("nw-orders-db");
        var task =
                new WorkerTaskProcessor.ClaimedTask(
                        UUID.randomUUID(),
                        "REC-0004",
                        "RECOVERY_ACTION",
                        UUID.randomUUID(),
                        serviceId,
                        "restart-nginx-demo",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        Instant.parse("2026-11-29T10:15:00Z"),
                        "corr-4");

        processor.executeClaimedTask(task);

        assertThat(fakeDocker.restarted).isEmpty();
        verify(auditLogger)
                .record(
                        eq("WORKER_TASK_EXECUTION_FAILED"),
                        eq("WORKER_TASK"),
                        anyString(),
                        any(),
                        eq("corr-4"),
                        any());
    }

    static class FakeDockerGateway implements DockerGateway {
        final Map<String, ContainerSnapshot> containers = new java.util.HashMap<>();
        final List<String> restarted = new ArrayList<>();

        @Override
        public ContainerSnapshot inspect(String containerName) {
            return containers.getOrDefault(
                    containerName,
                    new ContainerSnapshot(false, "", "not_found", -1, false, 0, Map.of()));
        }

        @Override
        public String fetchLogsTail(String containerName, int tailLines, int maxBytes) {
            return "INFO starting\npassword=topsecret";
        }

        @Override
        public void restartContainer(String containerName, int timeoutSeconds) {
            restarted.add(containerName);
        }

        @Override
        public void stopContainer(String containerName, int timeoutSeconds) {}

        @Override
        public void startContainer(String containerName) {}
    }
}

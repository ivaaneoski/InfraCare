package com.infracare.api.diagnostic.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RunbookLoaderTest {

    @Test
    void loadsAllRepositoryRunbooksSuccessfully() {
        Path dir = Path.of("..", "..", "demo", "runbooks");
        Map<String, RunbookDefinition> runbooks = RunbookLoader.loadDirectory(dir);

        assertThat(runbooks)
                .containsKeys(
                        "web-endpoint-unavailable",
                        "api-service-unavailable",
                        "database-connection-failure",
                        "high-cpu",
                        "tcp-endpoint-unreachable",
                        "scrape-target-down",
                        "host-resource-pressure");

        RunbookDefinition highCpu = runbooks.get("high-cpu");
        assertThat(highCpu.suggestions()).noneMatch(s -> s.actionId() != null);
    }

    @Test
    void rejectsInvalidRunbookWithClearError() {
        String badYaml =
                """
                id: broken-runbook
                title: Broken
                applies_to:
                  alert_names: [Test]
                  service_types: [WEB]
                evidence:
                  - id: p1
                    collector: arbitrary_shell
                findings: []
                """;
        assertThatThrownBy(
                        () ->
                                RunbookLoader.parse(
                                        new ByteArrayInputStream(
                                                badYaml.getBytes(StandardCharsets.UTF_8)),
                                        "broken.yml"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unsupported collector");
    }
}

package com.infracare.api.diagnostic.domain;

import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.contracts.ServiceType;
import jakarta.annotation.PostConstruct;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

@Component
public class RunbookRegistry {

    private final InfraCareProperties properties;
    private final AtomicReference<Map<String, RunbookDefinition>> runbooks =
            new AtomicReference<>(Map.of());

    public RunbookRegistry(InfraCareProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        reload();
    }

    public synchronized int reload() {
        Path dir = resolveDirectory();
        Map<String, RunbookDefinition> loaded = RunbookLoader.loadDirectory(dir);
        validatePolicyRules(loaded);
        runbooks.set(loaded);
        return loaded.size();
    }

    public Collection<RunbookDefinition> all() {
        return runbooks.get().values();
    }

    public Optional<RunbookDefinition> findFor(
            String runbookIdHint, String alertName, ServiceType serviceType) {
        Map<String, RunbookDefinition> current = runbooks.get();
        if (runbookIdHint != null && current.containsKey(runbookIdHint)) {
            return Optional.of(current.get(runbookIdHint));
        }
        if (alertName != null && !alertName.isBlank()) {
            Optional<RunbookDefinition> byAlertAndType =
                    current.values().stream()
                            .filter(
                                    rb ->
                                            rb.appliesTo().alertNames().contains(alertName)
                                                    && (rb.appliesTo().serviceTypes().isEmpty()
                                                            || rb.appliesTo()
                                                                    .serviceTypes()
                                                                    .contains(serviceType)))
                            .findFirst();
            if (byAlertAndType.isPresent()) {
                return byAlertAndType;
            }
        }
        return current.values().stream()
                .filter(rb -> rb.appliesTo().serviceTypes().contains(serviceType))
                .findFirst();
    }

    private void validatePolicyRules(Map<String, RunbookDefinition> loaded) {
        RunbookDefinition highCpu = loaded.get("high-cpu");
        if (highCpu != null) {
            boolean offersTermination =
                    highCpu.suggestions().stream()
                            .anyMatch(
                                    s ->
                                            s.actionId() != null
                                                    && (s.actionId().contains("kill")
                                                            || s.actionId().contains("stop")
                                                            || s.actionId().contains("terminate")));
            if (offersTermination) {
                throw new IllegalStateException(
                        "high-cpu runbook MUST NOT offer process termination actions");
            }
        }
    }

    private Path resolveDirectory() {
        String configured = properties.runbooksDir();
        if (configured != null && !configured.isBlank()) {
            Path p = Path.of(configured);
            if (Files.isDirectory(p)) {
                return p;
            }
        }
        for (String fallback : ListOfFallbacks()) {
            Path p = Path.of(fallback);
            if (Files.isDirectory(p)) {
                return p;
            }
        }
        throw new IllegalStateException(
                "Runbooks directory not found (configured: " + configured + ")");
    }

    private static java.util.List<String> ListOfFallbacks() {
        return java.util.List.of("demo/runbooks", "../../demo/runbooks", "/config/runbooks");
    }
}

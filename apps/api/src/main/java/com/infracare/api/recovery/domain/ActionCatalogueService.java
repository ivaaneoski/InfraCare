package com.infracare.api.recovery.domain;

import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.contracts.ActionCatalogue;
import com.infracare.contracts.ActionCatalogueLoader;
import com.infracare.contracts.RecoveryActionDefinition;
import jakarta.annotation.PostConstruct;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class ActionCatalogueService {

    private final InfraCareProperties properties;
    private ActionCatalogue catalogue;

    public ActionCatalogueService(InfraCareProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        Path path = resolvePath();
        this.catalogue = ActionCatalogueLoader.load(path);
    }

    public ActionCatalogue catalogue() {
        return catalogue;
    }

    public Collection<RecoveryActionDefinition> allActions() {
        return catalogue.allActions();
    }

    public Optional<RecoveryActionDefinition> findAction(String actionId) {
        return catalogue.findAction(actionId);
    }

    public Optional<String> resolveContainerTarget(String actionId, String serviceKey) {
        return catalogue.resolveContainerTarget(actionId, serviceKey);
    }

    private Path resolvePath() {
        String configured = properties.cataloguePath();
        if (configured != null && !configured.isBlank()) {
            Path p = Path.of(configured);
            if (Files.isRegularFile(p)) {
                return p;
            }
        }
        for (String fallback :
                List.of(
                        "deploy/recovery-actions.yml",
                        "../../deploy/recovery-actions.yml",
                        "/config/recovery-actions.yml")) {
            Path p = Path.of(fallback);
            if (Files.isRegularFile(p)) {
                return p;
            }
        }
        throw new IllegalStateException(
                "Recovery action catalogue not found (configured: " + configured + ")");
    }
}

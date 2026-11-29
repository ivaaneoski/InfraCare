package com.infracare.worker;

import com.infracare.contracts.ActionCatalogue;
import com.infracare.contracts.ActionCatalogueLoader;
import jakarta.annotation.PostConstruct;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class WorkerCatalogueService {

    private final WorkerProperties properties;
    private ActionCatalogue catalogue;

    public WorkerCatalogueService(WorkerProperties properties) {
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
                "Worker action catalogue not found (configured: " + configured + ")");
    }
}

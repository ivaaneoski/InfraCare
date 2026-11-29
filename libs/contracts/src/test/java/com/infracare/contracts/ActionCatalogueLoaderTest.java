package com.infracare.contracts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ActionCatalogueLoaderTest {

    @Test
    void loadsCanonicalDeployCatalogue() {
        Path path = Path.of("..", "..", "deploy", "recovery-actions.yml");
        ActionCatalogue catalogue = ActionCatalogueLoader.load(path);

        assertThat(catalogue.version()).isEqualTo(1);
        assertThat(catalogue.allActions()).hasSize(3);
        assertThat(catalogue.resolveContainerTarget("restart-nginx-demo", "nw-storefront"))
                .contains("infracare-nw-storefront");
        assertThat(catalogue.resolveContainerTarget("restart-nginx-demo", "nw-orders-db"))
                .isEmpty();
    }

    @Test
    void rejectsContainerNameWithoutInfraCarePrefix() {
        String yaml =
                """
                version: 1
                actions:
                  - id: bad-action
                    description: Bad container name
                    type: CONTAINER_RESTART
                    requires_approval: true
                    timeout_seconds: 30
                    verification: HTTP_HEALTH_CHECK
                    service_types: [WEB]
                    targets:
                      nw-storefront: prod-db
                """;
        assertThatThrownBy(
                        () ->
                                ActionCatalogueLoader.load(
                                        new ByteArrayInputStream(
                                                yaml.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(ActionCatalogueException.class)
                .hasMessageContaining("infracare-");
    }
}

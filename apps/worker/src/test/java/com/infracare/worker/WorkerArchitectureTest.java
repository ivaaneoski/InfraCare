package com.infracare.worker;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

class WorkerArchitectureTest {

    @Test
    void workerMustExposeNoInboundControllersAndUseNoShellExecution() {
        JavaClasses workerClasses =
                new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages("com.infracare.worker");

        ArchRule noControllers =
                noClasses()
                        .should()
                        .beAnnotatedWith(RestController.class)
                        .orShould()
                        .beAnnotatedWith(Controller.class);

        ArchRule noProcessBuilder =
                noClasses()
                        .should()
                        .dependOnClassesThat()
                        .haveFullyQualifiedName(ProcessBuilder.class.getName());

        noControllers.check(workerClasses);
        noProcessBuilder.check(workerClasses);
    }
}

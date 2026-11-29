package com.infracare.api;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

class ArchitectureRulesTest {

    private static final JavaClasses API_CLASSES =
            new ClassFileImporter()
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .importPackages("com.infracare.api");

    @Test
    void apiMustNotUseDockerJavaOrProcessExecution() {
        ArchRule noDockerJava =
                noClasses()
                        .should()
                        .dependOnClassesThat()
                        .resideInAnyPackage("com.github.dockerjava..");

        ArchRule noProcessBuilder =
                noClasses()
                        .should()
                        .dependOnClassesThat()
                        .haveFullyQualifiedName(ProcessBuilder.class.getName());

        ArchRule noRuntimeExec =
                noClasses()
                        .should()
                        .callMethod(Runtime.class, "exec", String.class)
                        .orShould()
                        .callMethod(Runtime.class, "exec", String[].class);

        noDockerJava.check(API_CLASSES);
        noProcessBuilder.check(API_CLASSES);
        noRuntimeExec.check(API_CLASSES);
    }

    @Test
    void controllersMustNotAccessRepositoriesDirectly() {
        ArchRule rule =
                noClasses()
                        .that()
                        .resideInAPackage("..web..")
                        .should()
                        .dependOnClassesThat()
                        .areAssignableTo(Repository.class);
        rule.check(API_CLASSES);
    }

    @Test
    void domainMustNotDependOnWeb() {
        ArchRule rule =
                noClasses()
                        .that()
                        .resideInAPackage("com.infracare.api..domain..")
                        .should()
                        .dependOnClassesThat()
                        .resideInAPackage("com.infracare.api..web..");
        rule.check(API_CLASSES);
    }

    @Test
    void controllersMustNotExposeJpaEntitiesInSignatures() {
        ArchRule rule =
                methods()
                        .that()
                        .areDeclaredInClassesThat()
                        .areAnnotatedWith(RestController.class)
                        .and()
                        .arePublic()
                        .should()
                        .notHaveRawReturnType(
                                com.tngtech.archunit.base.DescribedPredicate.describe(
                                        "annotated with @Entity",
                                        c -> c.isAnnotatedWith(Entity.class)));
        rule.check(API_CLASSES);
    }

    @Test
    void featurePackagesMustBeAcyclic() {
        slices().matching("com.infracare.api.(*)..").should().beFreeOfCycles().check(API_CLASSES);
    }

    @Test
    void onlyRecoveryAndLabMayWriteWorkerTasks() {
        ArchRule rule =
                noClasses()
                        .that()
                        .resideOutsideOfPackages("..recovery..", "..lab..")
                        .should()
                        .dependOnClassesThat()
                        .haveSimpleName("WorkerTaskRepository");
        rule.check(API_CLASSES);
    }

    @Test
    void contractsMustRemainPlainJavaWithoutSpringOrJpa() {
        JavaClasses contractClasses =
                new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages("com.infracare.contracts");

        ArchRule noSpringOrJpa =
                noClasses()
                        .should()
                        .dependOnClassesThat()
                        .resideInAnyPackage(
                                "org.springframework..",
                                "jakarta.persistence..",
                                "org.hibernate..");

        noSpringOrJpa.check(contractClasses);
    }
}

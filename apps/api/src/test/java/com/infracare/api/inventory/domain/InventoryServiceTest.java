package com.infracare.api.inventory.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.inventory.persistence.AssetRepository;
import com.infracare.api.inventory.persistence.CustomerRepository;
import com.infracare.api.inventory.persistence.ServiceDependencyEntity;
import com.infracare.api.inventory.persistence.ServiceDependencyRepository;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.inventory.persistence.ServiceRepository;
import com.infracare.api.inventory.persistence.SloTargetRepository;
import com.infracare.contracts.Criticality;
import com.infracare.contracts.HealthCheckType;
import com.infracare.contracts.ServiceType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InventoryServiceTest {

    private ServiceRepository serviceRepository;
    private ServiceDependencyRepository dependencyRepository;
    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        AssetRepository assetRepository = mock(AssetRepository.class);
        serviceRepository = mock(ServiceRepository.class);
        dependencyRepository = mock(ServiceDependencyRepository.class);
        SloTargetRepository sloTargetRepository = mock(SloTargetRepository.class);
        AuditService auditService = mock(AuditService.class);
        InfraCareProperties props =
                new InfraCareProperties(
                        true,
                        "",
                        "http://localhost:8080",
                        "",
                        "",
                        "",
                        null,
                        null,
                        null,
                        null,
                        new InfraCareProperties.ProbeProperties(
                                List.of("nw-storefront", "nw-orders-db")),
                        null,
                        null);
        inventoryService =
                new InventoryService(
                        customerRepository,
                        assetRepository,
                        serviceRepository,
                        dependencyRepository,
                        sloTargetRepository,
                        auditService,
                        props,
                        Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void validatesHealthCheckTargetAgainstSsrfAllowlist() {
        assertThatCode(
                        () ->
                                inventoryService.validateHealthCheckTarget(
                                        HealthCheckType.HTTP, "http://nw-storefront:8080/healthz"))
                .doesNotThrowAnyException();

        assertThatCode(
                        () ->
                                inventoryService.validateHealthCheckTarget(
                                        HealthCheckType.TCP, "nw-orders-db:5432"))
                .doesNotThrowAnyException();

        assertThatThrownBy(
                        () ->
                                inventoryService.validateHealthCheckTarget(
                                        HealthCheckType.HTTP, "http://169.254.169.254/latest"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("TARGET_HOST_NOT_ALLOWED");
    }

    @Test
    void rejectsCyclicServiceDependencies() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();

        for (UUID id : List.of(a, b, c)) {
            ServiceEntity svc =
                    new ServiceEntity(
                            id,
                            UUID.randomUUID(),
                            null,
                            "svc-" + id.toString().substring(0, 4),
                            "Service",
                            ServiceType.API,
                            "demo",
                            null,
                            HealthCheckType.NONE,
                            null,
                            null,
                            Criticality.MEDIUM,
                            null,
                            List.of(),
                            null,
                            "ACTIVE",
                            Instant.now());
            when(serviceRepository.findById(id)).thenReturn(Optional.of(svc));
        }

        // Existing: B -> A, C -> B. Attempting A -> C creates A -> C -> B -> A cycle!
        when(dependencyRepository.findAll())
                .thenReturn(
                        List.of(
                                new ServiceDependencyEntity(b, a),
                                new ServiceDependencyEntity(c, b)));

        assertThatThrownBy(() -> inventoryService.replaceDependencies(a, List.of(c), "admin"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("DEPENDENCY_CYCLE");
    }
}

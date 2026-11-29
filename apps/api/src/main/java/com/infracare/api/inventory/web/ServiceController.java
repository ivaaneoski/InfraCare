package com.infracare.api.inventory.web;

import com.infracare.api.common.web.PageResponse;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.inventory.persistence.SloTargetEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.contracts.Criticality;
import com.infracare.contracts.HealthCheckType;
import com.infracare.contracts.ServiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/services")
public class ServiceController {

    private final InventoryService inventoryService;

    public ServiceController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public PageResponse<ServiceDto> list(
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) ServiceType serviceType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                inventoryService
                        .listServices(
                                customerId,
                                serviceType,
                                PageRequest.of(Math.max(page, 0), safeSize, Sort.by("name")))
                        .map(ServiceDto::from));
    }

    @GetMapping("/{id}")
    public ServiceDto get(@PathVariable UUID id) {
        return ServiceDto.from(inventoryService.requireService(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceDto create(
            @Valid @RequestBody CreateServiceRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return ServiceDto.from(
                inventoryService.createService(
                        request.customerId(),
                        request.assetId(),
                        request.serviceKey(),
                        request.name(),
                        request.serviceType(),
                        request.environment(),
                        request.endpoint(),
                        request.healthCheckType(),
                        request.healthCheckTarget(),
                        request.containerRef(),
                        request.criticality(),
                        request.ownerTeam(),
                        request.tags(),
                        request.description(),
                        actor.getUsername()));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceDto update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateServiceRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return ServiceDto.from(
                inventoryService.updateService(
                        id,
                        request.name(),
                        request.endpoint(),
                        request.healthCheckType(),
                        request.healthCheckTarget(),
                        request.criticality(),
                        request.ownerTeam(),
                        request.tags(),
                        request.description(),
                        request.status(),
                        actor.getUsername()));
    }

    @GetMapping("/{id}/dependencies")
    public DependencyDto getDependencies(@PathVariable UUID id) {
        InventoryService.DependencyGraph graph = inventoryService.getDependencies(id);
        return new DependencyDto(
                graph.upstream().stream().map(ServiceDto::from).toList(),
                graph.downstream().stream().map(ServiceDto::from).toList());
    }

    @PutMapping("/{id}/dependencies")
    @PreAuthorize("hasRole('ADMIN')")
    public DependencyDto replaceDependencies(
            @PathVariable UUID id,
            @Valid @RequestBody ReplaceDependenciesRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        InventoryService.DependencyGraph graph =
                inventoryService.replaceDependencies(
                        id, request.dependsOnServiceIds(), actor.getUsername());
        return new DependencyDto(
                graph.upstream().stream().map(ServiceDto::from).toList(),
                graph.downstream().stream().map(ServiceDto::from).toList());
    }

    @GetMapping("/{id}/slo")
    public SloDto getSlo(@PathVariable UUID id) {
        inventoryService.requireService(id);
        return inventoryService
                .findSloTarget(id)
                .map(SloDto::from)
                .orElse(new SloDto(id, new BigDecimal("99.500"), 7, null));
    }

    @PutMapping("/{id}/slo")
    @PreAuthorize("hasRole('LEAD')")
    public SloDto updateSlo(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSloRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return SloDto.from(
                inventoryService.upsertSloTarget(
                        id, request.targetPercent(), request.windowDays(), actor.getUsername()));
    }

    public record CreateServiceRequest(
            @NotNull UUID customerId,
            UUID assetId,
            @NotBlank
                    @Size(min = 2, max = 64)
                    @Pattern(
                            regexp = "^[a-z0-9-]+$",
                            message = "must be lowercase alphanumeric/hyphen")
                    String serviceKey,
            @NotBlank @Size(max = 128) String name,
            @NotNull ServiceType serviceType,
            @NotBlank @Size(max = 32) String environment,
            @Size(max = 512) String endpoint,
            @NotNull HealthCheckType healthCheckType,
            @Size(max = 512) String healthCheckTarget,
            @Size(max = 128) String containerRef,
            @NotNull Criticality criticality,
            @Size(max = 128) String ownerTeam,
            List<String> tags,
            @Size(max = 2000) String description) {}

    public record UpdateServiceRequest(
            @Size(max = 128) String name,
            @Size(max = 512) String endpoint,
            HealthCheckType healthCheckType,
            @Size(max = 512) String healthCheckTarget,
            Criticality criticality,
            @Size(max = 128) String ownerTeam,
            List<String> tags,
            @Size(max = 2000) String description,
            String status) {}

    public record ReplaceDependenciesRequest(@NotNull List<UUID> dependsOnServiceIds) {}

    public record UpdateSloRequest(
            @NotNull @DecimalMin("50.0") @DecimalMax("100.0") BigDecimal targetPercent,
            int windowDays) {}

    public record DependencyDto(List<ServiceDto> upstream, List<ServiceDto> downstream) {}

    public record SloDto(
            UUID serviceId, BigDecimal targetPercent, int windowDays, Instant updatedAt) {
        public static SloDto from(SloTargetEntity e) {
            return new SloDto(
                    e.getServiceId(), e.getTargetPercent(), e.getWindowDays(), e.getUpdatedAt());
        }
    }

    public record ServiceDto(
            UUID id,
            UUID customerId,
            UUID assetId,
            String serviceKey,
            String name,
            ServiceType serviceType,
            String environment,
            String endpoint,
            HealthCheckType healthCheckType,
            String healthCheckTarget,
            String containerRef,
            Criticality criticality,
            String ownerTeam,
            List<String> tags,
            String description,
            String status,
            Instant createdAt,
            Instant updatedAt) {
        public static ServiceDto from(ServiceEntity e) {
            return new ServiceDto(
                    e.getId(),
                    e.getCustomerId(),
                    e.getAssetId(),
                    e.getServiceKey(),
                    e.getName(),
                    e.getServiceType(),
                    e.getEnvironment(),
                    e.getEndpoint(),
                    e.getHealthCheckType(),
                    e.getHealthCheckTarget(),
                    e.getContainerRef(),
                    e.getCriticality(),
                    e.getOwnerTeam(),
                    e.getTags(),
                    e.getDescription(),
                    e.getStatus(),
                    e.getCreatedAt(),
                    e.getUpdatedAt());
        }
    }
}

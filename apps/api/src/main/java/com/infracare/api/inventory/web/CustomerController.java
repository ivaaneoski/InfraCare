package com.infracare.api.inventory.web;

import com.infracare.api.common.web.PageResponse;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.AssetEntity;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.contracts.CustomerKind;
import com.infracare.contracts.CustomerStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final InventoryService inventoryService;

    public CustomerController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public PageResponse<CustomerDto> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                inventoryService
                        .listCustomers(PageRequest.of(Math.max(page, 0), safeSize, Sort.by("name")))
                        .map(CustomerDto::from));
    }

    @GetMapping("/{id}")
    public CustomerDto get(@PathVariable UUID id) {
        return CustomerDto.from(inventoryService.requireCustomer(id));
    }

    @GetMapping("/{id}/services")
    public List<ServiceController.ServiceDto> services(@PathVariable UUID id) {
        return inventoryService.listServicesForCustomer(id).stream()
                .map(ServiceController.ServiceDto::from)
                .toList();
    }

    @GetMapping("/{id}/assets")
    public List<AssetDto> assets(@PathVariable UUID id) {
        return inventoryService.listAssetsForCustomer(id).stream().map(AssetDto::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public CustomerDto create(
            @Valid @RequestBody CreateCustomerRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return CustomerDto.from(
                inventoryService.createCustomer(
                        request.customerKey(),
                        request.name(),
                        request.description(),
                        request.kind(),
                        Boolean.TRUE.equals(request.sampleData()),
                        actor.getUsername()));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public CustomerDto update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCustomerRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return CustomerDto.from(
                inventoryService.updateCustomer(
                        id,
                        request.name(),
                        request.description(),
                        request.status(),
                        actor.getUsername()));
    }

    public record CreateCustomerRequest(
            @NotBlank
                    @Size(min = 2, max = 64)
                    @Pattern(
                            regexp = "^[a-z0-9-]+$",
                            message = "must be lowercase alphanumeric/hyphen")
                    String customerKey,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 2000) String description,
            @NotNull CustomerKind kind,
            Boolean sampleData) {}

    public record UpdateCustomerRequest(
            @Size(max = 128) String name,
            @Size(max = 2000) String description,
            CustomerStatus status) {}

    public record CustomerDto(
            UUID id,
            String customerKey,
            String name,
            String description,
            CustomerKind kind,
            CustomerStatus status,
            boolean sampleData,
            Instant createdAt,
            Instant updatedAt) {
        public static CustomerDto from(CustomerEntity e) {
            return new CustomerDto(
                    e.getId(),
                    e.getCustomerKey(),
                    e.getName(),
                    e.getDescription(),
                    e.getKind(),
                    e.getStatus(),
                    e.isSampleData(),
                    e.getCreatedAt(),
                    e.getUpdatedAt());
        }
    }

    public record AssetDto(
            UUID id,
            UUID customerId,
            String name,
            String assetType,
            String hostname,
            String environment,
            String status) {
        public static AssetDto from(AssetEntity e) {
            return new AssetDto(
                    e.getId(),
                    e.getCustomerId(),
                    e.getName(),
                    e.getAssetType(),
                    e.getHostname(),
                    e.getEnvironment(),
                    e.getStatus());
        }
    }
}

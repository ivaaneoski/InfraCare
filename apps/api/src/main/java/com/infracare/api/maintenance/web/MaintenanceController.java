package com.infracare.api.maintenance.web;

import com.infracare.api.maintenance.domain.MaintenanceService;
import com.infracare.api.maintenance.persistence.MaintenanceWindowEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/maintenance-windows")
public class MaintenanceController {

    private final MaintenanceService maintenanceService;

    public MaintenanceController(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    @GetMapping
    public List<MaintenanceWindowDto> list() {
        return maintenanceService.listAll().stream().map(MaintenanceWindowDto::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('LEAD')")
    public MaintenanceWindowDto create(
            @Valid @RequestBody CreateMaintenanceRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return MaintenanceWindowDto.from(
                maintenanceService.create(
                        request.scope(),
                        request.customerId(),
                        request.serviceId(),
                        request.startsAt(),
                        request.endsAt(),
                        request.reason(),
                        actor.getId(),
                        actor.getUsername()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('LEAD')")
    public MaintenanceWindowDto cancel(
            @PathVariable UUID id, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return MaintenanceWindowDto.from(maintenanceService.cancel(id, actor.getUsername()));
    }

    public record CreateMaintenanceRequest(
            @NotBlank String scope,
            @NotNull UUID customerId,
            UUID serviceId,
            @NotNull Instant startsAt,
            @NotNull Instant endsAt,
            @NotBlank @Size(max = 1000) String reason) {}

    public record MaintenanceWindowDto(
            UUID id,
            String scope,
            UUID customerId,
            UUID serviceId,
            Instant startsAt,
            Instant endsAt,
            String reason,
            UUID createdBy,
            String alertmanagerSilenceId,
            String status,
            Instant createdAt,
            Instant cancelledAt) {
        public static MaintenanceWindowDto from(MaintenanceWindowEntity e) {
            return new MaintenanceWindowDto(
                    e.getId(),
                    e.getScope(),
                    e.getCustomerId(),
                    e.getServiceId(),
                    e.getStartsAt(),
                    e.getEndsAt(),
                    e.getReason(),
                    e.getCreatedBy(),
                    e.getAlertmanagerSilenceId(),
                    e.getStatus(),
                    e.getCreatedAt(),
                    e.getCancelledAt());
        }
    }
}

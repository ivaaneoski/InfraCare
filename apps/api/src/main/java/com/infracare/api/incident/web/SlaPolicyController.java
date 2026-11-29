package com.infracare.api.incident.web;

import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.SlaPolicyEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.contracts.Priority;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sla-policies")
public class SlaPolicyController {

    private final IncidentService incidentService;

    public SlaPolicyController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @GetMapping
    public List<SlaPolicyDto> list() {
        return incidentService.listSlaPolicies().stream().map(SlaPolicyDto::from).toList();
    }

    @PutMapping("/{priority}")
    @PreAuthorize("hasRole('LEAD')")
    public SlaPolicyDto update(
            @PathVariable Priority priority,
            @Valid @RequestBody UpdateSlaPolicyRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return SlaPolicyDto.from(
                incidentService.updateSlaPolicy(
                        priority,
                        request.ackMinutes(),
                        request.resolveMinutes(),
                        actor.getUsername()));
    }

    public record UpdateSlaPolicyRequest(@Min(1) int ackMinutes, @Min(1) int resolveMinutes) {}

    public record SlaPolicyDto(
            Priority priority,
            int ackMinutes,
            int resolveMinutes,
            boolean sample,
            Instant updatedAt) {
        public static SlaPolicyDto from(SlaPolicyEntity e) {
            return new SlaPolicyDto(
                    e.getPriority(),
                    e.getAckMinutes(),
                    e.getResolveMinutes(),
                    e.isSample(),
                    e.getUpdatedAt());
        }
    }
}

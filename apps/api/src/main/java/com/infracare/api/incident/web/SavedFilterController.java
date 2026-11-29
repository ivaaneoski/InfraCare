package com.infracare.api.incident.web;

import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.SavedFilterEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/saved-filters")
public class SavedFilterController {

    private final IncidentService incidentService;

    public SavedFilterController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @GetMapping
    public List<SavedFilterDto> list(@AuthenticationPrincipal InfraCareUserDetails actor) {
        return incidentService.listSavedFilters(actor.getId()).stream()
                .map(SavedFilterDto::from)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ENGINEER')")
    public SavedFilterDto create(
            @Valid @RequestBody CreateSavedFilterRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return SavedFilterDto.from(
                incidentService.createSavedFilter(
                        actor.getId(), request.name(), request.definition()));
    }

    public record CreateSavedFilterRequest(
            @NotBlank @Size(max = 128) String name, @NotNull Map<String, Object> definition) {}

    public record SavedFilterDto(
            UUID id,
            String name,
            Map<String, Object> definition,
            boolean systemFilter,
            Instant createdAt) {
        public static SavedFilterDto from(SavedFilterEntity e) {
            return new SavedFilterDto(
                    e.getId(),
                    e.getName(),
                    e.getDefinition(),
                    e.isSystemFilter(),
                    e.getCreatedAt());
        }
    }
}

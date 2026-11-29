package com.infracare.api.lab.web;

import com.infracare.api.lab.domain.LabService;
import com.infracare.api.security.domain.InfraCareUserDetails;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/lab")
@ConditionalOnProperty(name = "infracare.lab-mode", havingValue = "true")
public class LabController {

    private final LabService labService;

    public LabController(LabService labService) {
        this.labService = labService;
    }

    @GetMapping("/scenarios")
    @PreAuthorize("hasRole('ENGINEER')")
    public List<LabService.ScenarioDefinition> scenarios() {
        return labService.listScenarios();
    }

    @GetMapping("/status")
    @PreAuthorize("hasRole('ENGINEER')")
    public Map<String, Object> status() {
        return Map.of("labMode", true, "scenarios", labService.listScenarios());
    }

    @PostMapping("/scenarios/{id}/inject")
    @PreAuthorize("hasRole('ENGINEER')")
    public Map<String, Object> inject(
            @PathVariable String id, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return labService.inject(id, actor.getUsername());
    }

    @PostMapping("/scenarios/{id}/reset")
    @PreAuthorize("hasRole('ENGINEER')")
    public Map<String, Object> reset(
            @PathVariable String id, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return labService.reset(id, actor.getUsername());
    }
}

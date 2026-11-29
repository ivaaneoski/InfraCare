package com.infracare.api.diagnostic.web;

import com.infracare.api.diagnostic.domain.DiagnosticService;
import com.infracare.api.diagnostic.domain.RunbookDefinition;
import com.infracare.api.diagnostic.domain.RunbookRegistry;
import com.infracare.api.security.domain.InfraCareUserDetails;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class DiagnosticController {

    private final DiagnosticService diagnosticService;
    private final RunbookRegistry runbookRegistry;

    public DiagnosticController(
            DiagnosticService diagnosticService, RunbookRegistry runbookRegistry) {
        this.diagnosticService = diagnosticService;
        this.runbookRegistry = runbookRegistry;
    }

    @GetMapping("/incidents/{id}/diagnostics")
    public DiagnosticService.DiagnosticReport getDiagnostics(
            @PathVariable UUID id, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return diagnosticService.getOrCollect(
                id, false, actor == null ? "system" : actor.getUsername());
    }

    @PostMapping("/incidents/{id}/diagnostics/refresh")
    @PreAuthorize("hasRole('ENGINEER')")
    public DiagnosticService.DiagnosticReport refreshDiagnostics(
            @PathVariable UUID id, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return diagnosticService.getOrCollect(id, true, actor.getUsername());
    }

    @GetMapping("/admin/runbooks")
    @PreAuthorize("hasRole('ADMIN')")
    public Collection<RunbookDefinition> listRunbooks() {
        return runbookRegistry.all();
    }

    @PostMapping("/admin/runbooks/reload")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> reloadRunbooks() {
        int count = runbookRegistry.reload();
        return Map.of("reloaded", count);
    }
}

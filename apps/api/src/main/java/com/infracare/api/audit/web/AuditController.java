package com.infracare.api.audit.web;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.web.PageResponse;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
@PreAuthorize("hasRole('ADMIN')")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public PageResponse<AuditEventDto> list(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) UUID incidentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable =
                PageRequest.of(
                        Math.max(page, 0),
                        safeSize,
                        Sort.by(Sort.Direction.DESC, "occurredAt", "id"));
        return PageResponse.from(
                auditService
                        .search(eventType, entityType, incidentId, pageable)
                        .map(AuditEventDto::from));
    }

    @GetMapping("/verify")
    public AuditService.AuditVerificationResult verify() {
        return auditService.verifyChain();
    }
}

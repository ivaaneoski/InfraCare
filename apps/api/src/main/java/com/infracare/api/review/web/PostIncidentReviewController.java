package com.infracare.api.review.web;

import com.infracare.api.review.domain.PostIncidentReviewService;
import com.infracare.api.review.persistence.PostIncidentReviewEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/incidents/{incidentId}/review")
public class PostIncidentReviewController {

    private final PostIncidentReviewService reviewService;

    public PostIncidentReviewController(PostIncidentReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    public ReviewDto get(
            @PathVariable UUID incidentId, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return ReviewDto.from(reviewService.getOrGenerateDraft(incidentId, actor.getId()));
    }

    @PutMapping
    @PreAuthorize("hasRole('LEAD')")
    public ReviewDto update(
            @PathVariable UUID incidentId,
            @Valid @RequestBody UpdateReviewRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return ReviewDto.from(
                reviewService.update(
                        incidentId,
                        request.impact(),
                        request.rootCause(),
                        request.wentWell(),
                        request.improvements(),
                        request.actionItems(),
                        Boolean.TRUE.equals(request.finalizeReview()),
                        actor.getId(),
                        actor.getUsername()));
    }

    @GetMapping(value = "/export", produces = MediaType.TEXT_MARKDOWN_VALUE)
    public String export(
            @PathVariable UUID incidentId, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return reviewService.exportMarkdown(incidentId, actor.getId());
    }

    public record UpdateReviewRequest(
            @Size(max = 5000) String impact,
            @Size(max = 5000) String rootCause,
            @Size(max = 5000) String wentWell,
            @Size(max = 5000) String improvements,
            List<String> actionItems,
            Boolean finalizeReview) {}

    public record ReviewDto(
            UUID id,
            UUID incidentId,
            String draftMarkdown,
            String impact,
            String rootCause,
            String wentWell,
            String improvements,
            List<String> actionItems,
            String status,
            Instant createdAt,
            Instant updatedAt,
            Instant finalizedAt) {
        public static ReviewDto from(PostIncidentReviewEntity e) {
            return new ReviewDto(
                    e.getId(),
                    e.getIncidentId(),
                    e.getDraftMarkdown(),
                    e.getImpact(),
                    e.getRootCause(),
                    e.getWentWell(),
                    e.getImprovements(),
                    e.getActionItems(),
                    e.getStatus(),
                    e.getCreatedAt(),
                    e.getUpdatedAt(),
                    e.getFinalizedAt());
        }
    }
}

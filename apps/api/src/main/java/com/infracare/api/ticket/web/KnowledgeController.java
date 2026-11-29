package com.infracare.api.ticket.web;

import com.infracare.api.common.web.PageResponse;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.api.ticket.domain.TicketService;
import com.infracare.api.ticket.persistence.KnowledgeArticleEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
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
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {

    private final TicketService ticketService;

    public KnowledgeController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping
    public PageResponse<ArticleDto> list(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                ticketService
                        .searchKnowledge(q, PageRequest.of(Math.max(page, 0), safeSize))
                        .map(ArticleDto::from));
    }

    @GetMapping("/{id}")
    public ArticleDto get(@PathVariable UUID id) {
        return ArticleDto.from(ticketService.requireArticle(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ENGINEER')")
    public ArticleDto create(
            @Valid @RequestBody CreateArticleRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return ArticleDto.from(
                ticketService.createArticle(
                        request.title(),
                        request.bodyMarkdown(),
                        request.tags(),
                        actor.getId(),
                        actor.getUsername()));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ENGINEER')")
    public ArticleDto update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateArticleRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return ArticleDto.from(
                ticketService.updateArticle(
                        id,
                        request.title(),
                        request.bodyMarkdown(),
                        request.tags(),
                        actor.getUsername()));
    }

    public record CreateArticleRequest(
            @NotBlank @Size(max = 255) String title,
            @NotBlank @Size(max = 20000) String bodyMarkdown,
            List<String> tags) {}

    public record UpdateArticleRequest(
            @Size(max = 255) String title,
            @Size(max = 20000) String bodyMarkdown,
            List<String> tags) {}

    public record ArticleDto(
            UUID id,
            String title,
            String bodyMarkdown,
            List<String> tags,
            UUID authorId,
            Instant lastReviewedAt,
            Instant createdAt,
            Instant updatedAt) {
        public static ArticleDto from(KnowledgeArticleEntity e) {
            return new ArticleDto(
                    e.getId(),
                    e.getTitle(),
                    e.getBodyMarkdown(),
                    e.getTags(),
                    e.getAuthorId(),
                    e.getLastReviewedAt(),
                    e.getCreatedAt(),
                    e.getUpdatedAt());
        }
    }
}

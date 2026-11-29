package com.infracare.api.notification.web;

import com.infracare.api.common.web.PageResponse;
import com.infracare.api.notification.domain.NotificationService;
import com.infracare.api.notification.persistence.NotificationOutboxEntity;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("hasRole('LEAD')")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public PageResponse<NotificationDto> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                notificationService
                        .list(PageRequest.of(Math.max(page, 0), safeSize))
                        .map(NotificationDto::from));
    }

    public record NotificationDto(
            UUID id,
            String channel,
            String recipient,
            String subject,
            String status,
            int attempts,
            String lastError,
            Instant createdAt,
            Instant sentAt) {
        public static NotificationDto from(NotificationOutboxEntity e) {
            return new NotificationDto(
                    e.getId(),
                    e.getChannel(),
                    e.getRecipient(),
                    e.getSubject(),
                    e.getStatus(),
                    e.getAttempts(),
                    e.getLastError(),
                    e.getCreatedAt(),
                    e.getSentAt());
        }
    }
}

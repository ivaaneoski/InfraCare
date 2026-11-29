package com.infracare.api.notification.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationOutboxRepository
        extends JpaRepository<NotificationOutboxEntity, UUID> {

    List<NotificationOutboxEntity> findByStatusAndNextAttemptAtBeforeOrderByCreatedAtAsc(
            String status, Instant cutoff);

    Page<NotificationOutboxEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);
}

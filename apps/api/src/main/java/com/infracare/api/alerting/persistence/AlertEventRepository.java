package com.infracare.api.alerting.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertEventRepository extends JpaRepository<AlertEventEntity, UUID> {

    @Query(
            value =
                    """
                    SELECT * FROM alert_event a
                    WHERE a.fingerprint = :fingerprint
                      AND a.status = :status
                      AND a.starts_at = :startsAt
                      AND COALESCE(a.ends_at, '1970-01-01T00:00:00Z'::timestamptz) = COALESCE(CAST(:endsAt AS timestamptz), '1970-01-01T00:00:00Z'::timestamptz)
                    LIMIT 1
                    """,
            nativeQuery = true)
    Optional<AlertEventEntity> findDuplicate(
            @Param("fingerprint") String fingerprint,
            @Param("status") String status,
            @Param("startsAt") Instant startsAt,
            @Param("endsAt") Instant endsAt);

    Page<AlertEventEntity> findAllByOrderByReceivedAtDesc(Pageable pageable);

    Page<AlertEventEntity> findByMappingStatusOrderByReceivedAtDesc(
            String mappingStatus, Pageable pageable);
}

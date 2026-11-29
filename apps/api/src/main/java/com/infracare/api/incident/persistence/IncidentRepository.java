package com.infracare.api.incident.persistence;

import com.infracare.contracts.IncidentStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IncidentRepository
        extends JpaRepository<IncidentEntity, UUID>, JpaSpecificationExecutor<IncidentEntity> {

    @Query(value = "SELECT nextval('incident_ref_seq')", nativeQuery = true)
    long nextReferenceNumber();

    @Query(
            "SELECT i FROM IncidentEntity i WHERE i.dedupeKey = :dedupeKey AND i.status NOT IN ('RESOLVED', 'CLOSED')")
    Optional<IncidentEntity> findActiveByDedupeKey(@Param("dedupeKey") String dedupeKey);

    Optional<IncidentEntity> findTopByDedupeKeyAndStatusAndResolvedAtAfterOrderByResolvedAtDesc(
            String dedupeKey, IncidentStatus status, Instant cutoff);

    List<IncidentEntity> findByServiceIdAndStatusNotIn(
            UUID serviceId, List<IncidentStatus> excludedStatuses);

    List<IncidentEntity> findByServiceIdInAndStatusNotIn(
            List<UUID> serviceIds, List<IncidentStatus> excludedStatuses);

    List<IncidentEntity> findByAlertResolvedAtIsNotNullAndAlertResolvedAtBeforeAndStatusIn(
            Instant cutoff, List<IncidentStatus> eligibleStatuses);

    List<IncidentEntity> findByStatusNotIn(List<IncidentStatus> excludedStatuses);
}

package com.infracare.api.audit.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditEventRepository
        extends JpaRepository<AuditEventEntity, Long>, JpaSpecificationExecutor<AuditEventEntity> {

    Optional<AuditEventEntity> findTopByOrderByIdDesc();

    Page<AuditEventEntity> findByIncidentIdOrderByOccurredAtDescIdDesc(
            UUID incidentId, Pageable pageable);

    List<AuditEventEntity> findAllByOrderByIdAsc();

    @Query(value = "SELECT pg_advisory_xact_lock(:lockKey)", nativeQuery = true)
    void acquireChainLock(@Param("lockKey") long lockKey);
}

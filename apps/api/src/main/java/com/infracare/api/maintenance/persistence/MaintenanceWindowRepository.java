package com.infracare.api.maintenance.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MaintenanceWindowRepository extends JpaRepository<MaintenanceWindowEntity, UUID> {

    @Query(
            "SELECT m FROM MaintenanceWindowEntity m WHERE m.status = 'ACTIVE' AND m.startsAt <= :now AND m.endsAt >= :now AND (m.serviceId = :serviceId OR (m.scope = 'CUSTOMER' AND m.customerId = :customerId))")
    List<MaintenanceWindowEntity> findActiveForService(
            @Param("customerId") UUID customerId,
            @Param("serviceId") UUID serviceId,
            @Param("now") Instant now);

    List<MaintenanceWindowEntity> findByStatusOrderByStartsAtDesc(String status);

    List<MaintenanceWindowEntity> findAllByOrderByStartsAtDesc();
}

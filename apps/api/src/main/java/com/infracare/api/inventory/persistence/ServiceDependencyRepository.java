package com.infracare.api.inventory.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ServiceDependencyRepository
        extends JpaRepository<ServiceDependencyEntity, ServiceDependencyEntity.Id> {

    List<ServiceDependencyEntity> findByIdServiceId(UUID serviceId);

    List<ServiceDependencyEntity> findByIdDependsOnServiceId(UUID dependsOnServiceId);

    @Modifying
    @Query("DELETE FROM ServiceDependencyEntity d WHERE d.id.serviceId = :serviceId")
    void deleteAllByServiceId(@Param("serviceId") UUID serviceId);
}

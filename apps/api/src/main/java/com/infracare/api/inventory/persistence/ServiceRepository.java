package com.infracare.api.inventory.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ServiceRepository
        extends JpaRepository<ServiceEntity, UUID>, JpaSpecificationExecutor<ServiceEntity> {

    List<ServiceEntity> findByCustomerIdOrderByNameAsc(UUID customerId);

    Optional<ServiceEntity> findByCustomerIdAndServiceKeyIgnoreCase(
            UUID customerId, String serviceKey);

    Optional<ServiceEntity> findByServiceKeyIgnoreCase(String serviceKey);
}

package com.infracare.api.inventory.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetRepository extends JpaRepository<AssetEntity, UUID> {
    List<AssetEntity> findByCustomerIdOrderByNameAsc(UUID customerId);
}

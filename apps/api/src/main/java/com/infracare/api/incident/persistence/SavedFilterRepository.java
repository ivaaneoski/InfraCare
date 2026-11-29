package com.infracare.api.incident.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavedFilterRepository extends JpaRepository<SavedFilterEntity, UUID> {

    @Query(
            "SELECT f FROM SavedFilterEntity f WHERE f.systemFilter = true OR f.ownerId = :ownerId ORDER BY f.systemFilter DESC, f.name ASC")
    List<SavedFilterEntity> findVisibleForUser(@Param("ownerId") UUID ownerId);
}

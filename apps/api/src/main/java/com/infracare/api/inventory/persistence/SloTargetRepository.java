package com.infracare.api.inventory.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SloTargetRepository extends JpaRepository<SloTargetEntity, UUID> {}

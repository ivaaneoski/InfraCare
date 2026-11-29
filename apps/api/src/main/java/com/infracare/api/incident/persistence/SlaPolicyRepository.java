package com.infracare.api.incident.persistence;

import com.infracare.contracts.Priority;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicyEntity, Priority> {}

package com.infracare.api.diagnostic.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiagnosticEvidenceRepository
        extends JpaRepository<DiagnosticEvidenceEntity, UUID> {

    List<DiagnosticEvidenceEntity> findByIncidentIdOrderByCollectedAtDesc(UUID incidentId);

    void deleteByIncidentId(UUID incidentId);
}

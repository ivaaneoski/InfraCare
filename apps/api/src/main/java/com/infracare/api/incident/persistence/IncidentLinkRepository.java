package com.infracare.api.incident.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentLinkRepository extends JpaRepository<IncidentLinkEntity, UUID> {
    List<IncidentLinkEntity> findByIncidentId(UUID incidentId);

    List<IncidentLinkEntity> findByLinkedTypeAndLinkedId(String linkedType, UUID linkedId);

    Optional<IncidentLinkEntity> findByIncidentIdAndLinkedTypeAndLinkedIdAndLinkType(
            UUID incidentId, String linkedType, UUID linkedId, String linkType);
}

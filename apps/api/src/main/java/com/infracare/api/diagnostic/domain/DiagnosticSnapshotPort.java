package com.infracare.api.diagnostic.domain;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface DiagnosticSnapshotPort {

    Optional<Map<String, Object>> latestSnapshotForIncident(UUID incidentId);

    void requestSnapshotIfMissing(UUID incidentId, UUID serviceId, String actorUsername);
}

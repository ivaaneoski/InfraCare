package com.infracare.api.common.domain;

import java.util.UUID;

public record IncidentDomainEvent(String type, UUID incidentId, String reference) {}

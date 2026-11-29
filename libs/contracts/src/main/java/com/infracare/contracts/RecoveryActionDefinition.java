package com.infracare.contracts;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public record RecoveryActionDefinition(
        String id,
        String description,
        RecoveryOperationType type,
        boolean requiresApproval,
        int timeoutSeconds,
        VerificationMode verification,
        List<ServiceType> serviceTypes,
        Map<String, String> targets) {

    public RecoveryActionDefinition {
        serviceTypes = serviceTypes == null ? List.of() : List.copyOf(serviceTypes);
        targets = targets == null ? Map.of() : Map.copyOf(targets);
    }

    public Optional<String> containerForService(String serviceKey) {
        if (serviceKey == null || serviceKey.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(targets.get(serviceKey));
    }

    public boolean supportsService(String serviceKey, ServiceType serviceType) {
        return containerForService(serviceKey).isPresent()
                && (serviceTypes.isEmpty() || serviceTypes.contains(serviceType));
    }
}

package com.infracare.contracts;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record ActionCatalogue(int version, Map<String, RecoveryActionDefinition> actionsById) {

    public ActionCatalogue {
        Map<String, RecoveryActionDefinition> copy = new LinkedHashMap<>();
        if (actionsById != null) {
            copy.putAll(actionsById);
        }
        actionsById = Map.copyOf(copy);
    }

    public Optional<RecoveryActionDefinition> findAction(String actionId) {
        if (actionId == null || actionId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(actionsById.get(actionId));
    }

    public Optional<String> resolveContainerTarget(String actionId, String serviceKey) {
        return findAction(actionId).flatMap(action -> action.containerForService(serviceKey));
    }

    public Collection<RecoveryActionDefinition> allActions() {
        return actionsById.values();
    }

    public List<RecoveryActionDefinition> actionsForService(
            String serviceKey, ServiceType serviceType) {
        return actionsById.values().stream()
                .filter(action -> action.supportsService(serviceKey, serviceType))
                .toList();
    }
}

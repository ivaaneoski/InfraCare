package com.infracare.contracts;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

public final class ActionCatalogueLoader {

    private static final int MAX_TIMEOUT_SECONDS = 600;

    private ActionCatalogueLoader() {}

    public static ActionCatalogue load(Path path) {
        if (path == null || !Files.exists(path)) {
            throw new ActionCatalogueException("Action catalogue file not found: " + path);
        }
        try (InputStream in = Files.newInputStream(path)) {
            return load(in);
        } catch (IOException ex) {
            throw new ActionCatalogueException("Failed to read action catalogue: " + path, ex);
        }
    }

    public static ActionCatalogue load(InputStream inputStream) {
        LoaderOptions options = new LoaderOptions();
        Yaml yaml = new Yaml(new SafeConstructor(options));
        Object loaded = yaml.load(inputStream);
        if (!(loaded instanceof Map<?, ?> root)) {
            throw new ActionCatalogueException("Action catalogue root must be a YAML map");
        }

        Object versionObj = root.get("version");
        if (!(versionObj instanceof Number versionNum) || versionNum.intValue() != 1) {
            throw new ActionCatalogueException("Action catalogue version must be 1");
        }

        Object actionsObj = root.get("actions");
        if (!(actionsObj instanceof List<?> rawActions) || rawActions.isEmpty()) {
            throw new ActionCatalogueException(
                    "Action catalogue must define a non-empty actions list");
        }

        Map<String, RecoveryActionDefinition> byId = new LinkedHashMap<>();
        for (Object item : rawActions) {
            if (!(item instanceof Map<?, ?> map)) {
                throw new ActionCatalogueException("Each action entry must be a YAML map");
            }
            RecoveryActionDefinition def = parseAction(map);
            if (byId.containsKey(def.id())) {
                throw new ActionCatalogueException("Duplicate action id: " + def.id());
            }
            byId.put(def.id(), def);
        }

        return new ActionCatalogue(versionNum.intValue(), byId);
    }

    private static RecoveryActionDefinition parseAction(Map<?, ?> map) {
        String id = requireNonBlankString(map, "id");
        String description = requireNonBlankString(map, "description");
        RecoveryOperationType type =
                parseEnum(
                        requireNonBlankString(map, "type"),
                        RecoveryOperationType.class,
                        "type",
                        id);
        boolean requiresApproval = parseBoolean(map.get("requires_approval"), true);
        int timeoutSeconds = parseTimeout(map.get("timeout_seconds"), id);
        VerificationMode verification =
                parseEnum(
                        requireNonBlankString(map, "verification"),
                        VerificationMode.class,
                        "verification",
                        id);
        List<ServiceType> serviceTypes = parseServiceTypes(map.get("service_types"), id);
        Map<String, String> targets = parseTargets(map.get("targets"), id);

        return new RecoveryActionDefinition(
                id,
                description,
                type,
                requiresApproval,
                timeoutSeconds,
                verification,
                serviceTypes,
                targets);
    }

    private static String requireNonBlankString(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String str) || str.isBlank()) {
            throw new ActionCatalogueException("Missing or blank required field: " + key);
        }
        return str.trim();
    }

    private static boolean parseBoolean(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        throw new ActionCatalogueException("requires_approval must be a boolean");
    }

    private static int parseTimeout(Object value, String actionId) {
        if (!(value instanceof Number num)) {
            throw new ActionCatalogueException(
                    "timeout_seconds must be a positive integer for action " + actionId);
        }
        int seconds = num.intValue();
        if (seconds < 5 || seconds > MAX_TIMEOUT_SECONDS) {
            throw new ActionCatalogueException(
                    "timeout_seconds must be between 5 and "
                            + MAX_TIMEOUT_SECONDS
                            + " for action "
                            + actionId);
        }
        return seconds;
    }

    private static <E extends Enum<E>> E parseEnum(
            String raw, Class<E> enumType, String field, String actionId) {
        try {
            return Enum.valueOf(enumType, raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new ActionCatalogueException(
                    "Invalid " + field + " '" + raw + "' for action " + actionId, ex);
        }
    }

    private static List<ServiceType> parseServiceTypes(Object value, String actionId) {
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            throw new ActionCatalogueException(
                    "service_types must be a non-empty list for action " + actionId);
        }
        List<ServiceType> result = new ArrayList<>();
        for (Object item : list) {
            result.add(
                    parseEnum(String.valueOf(item), ServiceType.class, "service_types", actionId));
        }
        return result;
    }

    private static Map<String, String> parseTargets(Object value, String actionId) {
        if (!(value instanceof Map<?, ?> rawMap) || rawMap.isEmpty()) {
            throw new ActionCatalogueException(
                    "targets must be a non-empty map for action " + actionId);
        }
        Map<String, String> targets = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
            String serviceKey = entry.getKey() == null ? "" : entry.getKey().toString().trim();
            String containerName =
                    entry.getValue() == null ? "" : entry.getValue().toString().trim();
            if (serviceKey.isEmpty() || containerName.isEmpty()) {
                throw new ActionCatalogueException(
                        "Invalid empty target mapping in action " + actionId);
            }
            if (!containerName.startsWith("infracare-")) {
                throw new ActionCatalogueException(
                        "Target container name must carry infracare- prefix in action " + actionId);
            }
            targets.put(serviceKey, containerName);
        }
        return targets;
    }
}

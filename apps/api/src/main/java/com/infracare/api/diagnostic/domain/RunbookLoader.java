package com.infracare.api.diagnostic.domain;

import com.infracare.contracts.EvidenceClassification;
import com.infracare.contracts.ServiceType;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

public final class RunbookLoader {

    private RunbookLoader() {}

    public static Map<String, RunbookDefinition> loadDirectory(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            throw new IllegalStateException("Runbooks directory does not exist: " + dir);
        }
        Map<String, RunbookDefinition> runbooks = new LinkedHashMap<>();
        try (Stream<Path> paths = Files.list(dir)) {
            List<Path> files =
                    paths.filter(
                                    p ->
                                            Files.isRegularFile(p)
                                                    && (p.toString().endsWith(".yml")
                                                            || p.toString().endsWith(".yaml")))
                            .sorted()
                            .toList();
            if (files.isEmpty()) {
                throw new IllegalStateException("No YAML runbook files found in " + dir);
            }
            for (Path file : files) {
                RunbookDefinition def = loadFile(file);
                if (runbooks.containsKey(def.id())) {
                    throw new IllegalStateException("Duplicate runbook id: " + def.id());
                }
                runbooks.put(def.id(), def);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read runbooks from " + dir, ex);
        }
        return Map.copyOf(runbooks);
    }

    public static RunbookDefinition loadFile(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return parse(in, file.toString());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read runbook file: " + file, ex);
        }
    }

    public static RunbookDefinition parse(InputStream in, String sourceName) {
        Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
        Object loaded = yaml.load(in);
        if (!(loaded instanceof Map<?, ?> root)) {
            throw new IllegalStateException("Invalid runbook YAML root in " + sourceName);
        }
        String id = requireString(root, "id", sourceName);
        String title = requireString(root, "title", sourceName);

        Map<?, ?> appliesMap = asMap(root.get("applies_to"), "applies_to", sourceName);
        List<String> alertNames = asStringList(appliesMap.get("alert_names"));
        List<ServiceType> serviceTypes = new ArrayList<>();
        for (String st : asStringList(appliesMap.get("service_types"))) {
            try {
                serviceTypes.add(ServiceType.valueOf(st));
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException(
                        "Invalid service_type '" + st + "' in runbook " + sourceName);
            }
        }

        List<RunbookDefinition.EvidenceSpec> evidence = new ArrayList<>();
        for (Object item : asList(root.get("evidence"), "evidence", sourceName)) {
            Map<?, ?> m = asMap(item, "evidence item", sourceName);
            String evId = requireString(m, "id", sourceName);
            String collector = requireString(m, "collector", sourceName);
            if (!List.of("probe", "prometheus", "worker", "inventory").contains(collector)) {
                throw new IllegalStateException(
                        "Unsupported collector '" + collector + "' in runbook " + id);
            }
            evidence.add(
                    new RunbookDefinition.EvidenceSpec(
                            evId,
                            collector,
                            optionalString(m, "query"),
                            optionalString(m, "field")));
        }

        List<RunbookDefinition.FindingRule> findings = new ArrayList<>();
        for (Object item : asList(root.get("findings"), "findings", sourceName)) {
            Map<?, ?> m = asMap(item, "finding item", sourceName);
            String fId = requireString(m, "id", sourceName);
            EvidenceClassification cls =
                    parseClassification(requireString(m, "classification", sourceName), sourceName);
            Map<?, ?> whenMap = asMap(m.get("when"), "finding.when", sourceName);
            RunbookDefinition.ConditionSpec cond =
                    new RunbookDefinition.ConditionSpec(
                            requireString(whenMap, "evidence", sourceName),
                            requireString(whenMap, "field", sourceName),
                            whenMap.get("equals"),
                            whenMap.get("in") == null ? List.of() : asStringList(whenMap.get("in")),
                            whenMap.get("gt") instanceof Number n ? n.doubleValue() : null);
            findings.add(
                    new RunbookDefinition.FindingRule(
                            fId,
                            cls,
                            optionalString(m, "rule_id"),
                            cond,
                            requireString(m, "text", sourceName)));
        }

        List<RunbookDefinition.SuggestionRule> suggestions = new ArrayList<>();
        Object rawSuggestions = root.get("suggestions");
        if (rawSuggestions != null) {
            for (Object item : asList(rawSuggestions, "suggestions", sourceName)) {
                Map<?, ?> m = asMap(item, "suggestion item", sourceName);
                String sId = requireString(m, "id", sourceName);
                EvidenceClassification cls =
                        parseClassification(
                                requireString(m, "classification", sourceName), sourceName);
                suggestions.add(
                        new RunbookDefinition.SuggestionRule(
                                sId,
                                cls,
                                asStringList(m.get("requires")),
                                asStringList(m.get("unless")),
                                optionalString(m, "action_id"),
                                requireString(m, "text", sourceName)));
            }
        }

        List<String> checklist = asStringList(root.get("checklist"));
        return new RunbookDefinition(
                id,
                title,
                new RunbookDefinition.AppliesTo(List.copyOf(alertNames), List.copyOf(serviceTypes)),
                List.copyOf(evidence),
                List.copyOf(findings),
                List.copyOf(suggestions),
                List.copyOf(checklist));
    }

    private static EvidenceClassification parseClassification(String raw, String source) {
        try {
            return EvidenceClassification.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Invalid classification '" + raw + "' in " + source);
        }
    }

    private static String requireString(Map<?, ?> map, String key, String source) {
        Object val = map.get(key);
        if (!(val instanceof String s) || s.isBlank()) {
            throw new IllegalStateException("Missing required field '" + key + "' in " + source);
        }
        return s.trim();
    }

    private static String optionalString(Map<?, ?> map, String key) {
        Object val = map.get(key);
        return val instanceof String s && !s.isBlank() ? s.trim() : null;
    }

    private static Map<?, ?> asMap(Object obj, String name, String source) {
        if (!(obj instanceof Map<?, ?> m)) {
            throw new IllegalStateException("Expected map for '" + name + "' in " + source);
        }
        return m;
    }

    private static List<?> asList(Object obj, String name, String source) {
        if (!(obj instanceof List<?> l)) {
            throw new IllegalStateException("Expected list for '" + name + "' in " + source);
        }
        return l;
    }

    private static List<String> asStringList(Object obj) {
        if (!(obj instanceof List<?> l)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object o : l) {
            if (o != null) {
                out.add(o.toString().trim());
            }
        }
        return out;
    }
}

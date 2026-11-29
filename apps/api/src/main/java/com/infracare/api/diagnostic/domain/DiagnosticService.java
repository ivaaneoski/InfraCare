package com.infracare.api.diagnostic.domain;

import com.infracare.api.alerting.domain.PrometheusClient;
import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.diagnostic.persistence.DiagnosticEvidenceEntity;
import com.infracare.api.diagnostic.persistence.DiagnosticEvidenceRepository;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.domain.ProbeService;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.EvidenceClassification;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DiagnosticService {

    private final RunbookRegistry runbookRegistry;
    private final DiagnosticEvidenceRepository evidenceRepository;
    private final IncidentService incidentService;
    private final InventoryService inventoryService;
    private final ProbeService probeService;
    private final PrometheusClient prometheusClient;
    private final ObjectProvider<DiagnosticSnapshotPort> snapshotPortProvider;
    private final AuditService auditService;
    private final Clock clock;

    public DiagnosticService(
            RunbookRegistry runbookRegistry,
            DiagnosticEvidenceRepository evidenceRepository,
            IncidentService incidentService,
            InventoryService inventoryService,
            ProbeService probeService,
            PrometheusClient prometheusClient,
            ObjectProvider<DiagnosticSnapshotPort> snapshotPortProvider,
            AuditService auditService,
            Clock clock) {
        this.runbookRegistry = runbookRegistry;
        this.evidenceRepository = evidenceRepository;
        this.incidentService = incidentService;
        this.inventoryService = inventoryService;
        this.probeService = probeService;
        this.prometheusClient = prometheusClient;
        this.snapshotPortProvider = snapshotPortProvider;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public DiagnosticReport getOrCollect(
            UUID incidentId, boolean forceRefresh, String actorUsername) {
        IncidentEntity incident = incidentService.requireIncident(incidentId);
        ServiceEntity service = inventoryService.requireService(incident.getServiceId());
        String alertName = incident.getLabels().get("alertname");
        String runbookHint = incident.getLabels().get("runbook_id");
        RunbookDefinition runbook =
                runbookRegistry
                        .findFor(runbookHint, alertName, service.getServiceType())
                        .orElse(null);

        if (forceRefresh) {
            snapshotPortProvider.ifAvailable(
                    port ->
                            port.requestSnapshotIfMissing(
                                    incidentId, service.getId(), actorUsername));
        }

        List<DiagnosticEvidenceEntity> existing =
                evidenceRepository.findByIncidentIdOrderByCollectedAtDesc(incidentId);
        if (!forceRefresh && !existing.isEmpty()) {
            return buildReportFromStored(incident, service, runbook, existing);
        }

        // Collect fresh evidence from approved collectors
        Map<String, Map<String, Object>> collectedById =
                collectEvidence(incident, service, runbook);
        evidenceRepository.deleteByIncidentId(incidentId);
        evidenceRepository.flush();

        Instant now = clock.instant();
        List<DiagnosticEvidenceEntity> savedEntities = new ArrayList<>();
        List<DiagnosticFinding> findings = new ArrayList<>();
        Set<String> matchedFindingIds = new HashSet<>();

        if (runbook != null) {
            for (RunbookDefinition.FindingRule rule : runbook.findings()) {
                if (matches(rule.when(), collectedById)) {
                    matchedFindingIds.add(rule.id());
                    String text = renderTemplate(rule.text(), service, collectedById);
                    DiagnosticFinding finding =
                            new DiagnosticFinding(
                                    rule.id(),
                                    rule.classification(),
                                    rule.ruleId(),
                                    rule.when().evidence(),
                                    text,
                                    now);
                    findings.add(finding);
                    savedEntities.add(
                            new DiagnosticEvidenceEntity(
                                    UUID.randomUUID(),
                                    incidentId,
                                    rule.when().evidence(),
                                    rule.id(),
                                    rule.classification(),
                                    Map.of(
                                            "text",
                                            text,
                                            "ruleId",
                                            rule.ruleId() == null ? "" : rule.ruleId()),
                                    now));
                }
            }
            for (RunbookDefinition.SuggestionRule sug : runbook.suggestions()) {
                boolean reqMet = matchedFindingIds.containsAll(sug.requires());
                boolean unlessTripped = sug.unless().stream().anyMatch(matchedFindingIds::contains);
                if (reqMet && !unlessTripped) {
                    String text = renderTemplate(sug.text(), service, collectedById);
                    savedEntities.add(
                            new DiagnosticEvidenceEntity(
                                    UUID.randomUUID(),
                                    incidentId,
                                    "runbook",
                                    sug.id(),
                                    sug.classification(),
                                    Map.of(
                                            "text",
                                            text,
                                            "actionId",
                                            sug.actionId() == null ? "" : sug.actionId()),
                                    now));
                }
            }
        }

        // Also store raw observed evidence snapshots for transparency
        for (Map.Entry<String, Map<String, Object>> entry : collectedById.entrySet()) {
            savedEntities.add(
                    new DiagnosticEvidenceEntity(
                            UUID.randomUUID(),
                            incidentId,
                            entry.getKey(),
                            "snapshot-" + entry.getKey(),
                            EvidenceClassification.OBSERVED,
                            entry.getValue(),
                            now));
        }

        evidenceRepository.saveAll(savedEntities);
        auditService.record(
                ActorType.SYSTEM,
                actorUsername == null ? "system" : actorUsername,
                "DIAGNOSTIC_COLLECTED",
                "INCIDENT",
                incidentId.toString(),
                incidentId,
                Map.of(
                        "reference",
                        incident.getReference(),
                        "runbookId",
                        runbook == null ? "none" : runbook.id(),
                        "findingsCount",
                        findings.size()));

        return buildReportFromStored(incident, service, runbook, savedEntities);
    }

    private Map<String, Map<String, Object>> collectEvidence(
            IncidentEntity incident, ServiceEntity service, RunbookDefinition runbook) {
        Map<String, Map<String, Object>> map = new LinkedHashMap<>();
        if (runbook == null) {
            return map;
        }
        for (RunbookDefinition.EvidenceSpec spec : runbook.evidence()) {
            switch (spec.collector()) {
                case "probe" -> {
                    ProbeService.ProbeResult pr = probeService.check(service);
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("configured", pr.configured());
                    m.put("success", pr.success());
                    m.put("status_code", pr.statusCode() == null ? 0 : pr.statusCode());
                    m.put("latency_ms", pr.latencyMs());
                    m.put("error", pr.error() == null ? "" : pr.error());
                    map.put(spec.id(), m);
                }
                case "prometheus" ->
                        map.put(spec.id(), runNamedPrometheusTemplate(spec.query(), service));
                case "inventory" -> {
                    IncidentService.ImpactSummary impact =
                            incidentService.getImpact(incident.getId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("active_count", impact.upstreamCauses().size());
                    if (!impact.upstreamCauses().isEmpty()) {
                        IncidentEntity up = impact.upstreamCauses().get(0);
                        ServiceEntity upSvc = inventoryService.requireService(up.getServiceId());
                        m.put("reference", up.getReference());
                        m.put("service", upSvc.getServiceKey());
                    } else {
                        m.put("reference", "");
                        m.put("service", "");
                    }
                    map.put(spec.id(), m);
                }
                case "worker" -> {
                    Optional<Map<String, Object>> snap =
                            snapshotPortProvider.getIfAvailable() == null
                                    ? Optional.empty()
                                    : snapshotPortProvider
                                            .getObject()
                                            .latestSnapshotForIncident(incident.getId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    if (snap.isPresent()) {
                        m.putAll(snap.get());
                        if (m.get("log_tail") instanceof String rawLog) {
                            m.put("log_tail", LogRedactor.redact(rawLog));
                        }
                    } else {
                        m.put("status", "pending_snapshot");
                        m.put("exit_code", -1);
                        m.put("oom_killed", false);
                        m.put("log_tail", "");
                    }
                    map.put(spec.id(), m);
                }
                default -> {}
            }
        }
        return map;
    }

    private Map<String, Object> runNamedPrometheusTemplate(
            String queryName, ServiceEntity service) {
        Map<String, Object> out = new LinkedHashMap<>();
        String svc = service.getServiceKey();
        if (queryName == null) {
            return out;
        }
        switch (queryName) {
            case "probe_success_history" -> {
                Double val =
                        prometheusClient
                                .querySingleScalar(
                                        "avg_over_time(probe_success{service=\""
                                                + svc
                                                + "\"}[15m])")
                                .orElse(null);
                out.put("value", val == null ? -1.0 : val);
            }
            case "service_cpu_usage" -> {
                Double val =
                        prometheusClient
                                .querySingleScalar(
                                        "avg_over_time(process_cpu_usage{service=\""
                                                + svc
                                                + "\"}[2m])")
                                .orElse(0.0);
                out.put("value", val);
            }
            case "scrape_target_up" -> {
                Double val =
                        prometheusClient
                                .querySingleScalar("up{service=\"" + svc + "\"}")
                                .orElse(1.0);
                out.put("value", val);
            }
            case "host_memory_used_ratio" -> {
                Double val =
                        prometheusClient
                                .querySingleScalar(
                                        "1 - (node_memory_MemAvailable_bytes / node_memory_MemTotal_bytes)")
                                .orElse(0.0);
                out.put("value", val);
            }
            case "host_disk_used_ratio" -> {
                Double val =
                        prometheusClient
                                .querySingleScalar(
                                        "max(1 - (node_filesystem_avail_bytes{fstype!~\"tmpfs|overlay\",mountpoint!~\"/usr/src.*\"} / node_filesystem_size_bytes{fstype!~\"tmpfs|overlay\",mountpoint!~\"/usr/src.*\"}))")
                                .orElse(0.0);
                out.put("value", val);
            }
            default -> {}
        }
        return out;
    }

    private boolean matches(
            RunbookDefinition.ConditionSpec cond, Map<String, Map<String, Object>> evidence) {
        Map<String, Object> ev = evidence.get(cond.evidence());
        if (ev == null) {
            return false;
        }
        Object val = ev.get(cond.field());
        if (val == null) {
            return false;
        }
        if (cond.equals() != null) {
            if (cond.equals() instanceof Boolean b) {
                return Boolean.valueOf(val.toString()).equals(b);
            }
            if (cond.equals() instanceof Number n && val instanceof Number vn) {
                return Double.compare(vn.doubleValue(), n.doubleValue()) == 0;
            }
            return cond.equals().toString().equalsIgnoreCase(val.toString());
        }
        if (cond.in() != null && !cond.in().isEmpty()) {
            return cond.in().stream().anyMatch(x -> x.equalsIgnoreCase(val.toString()));
        }
        if (cond.gt() != null && val instanceof Number vn) {
            return vn.doubleValue() > cond.gt();
        }
        return false;
    }

    private String renderTemplate(
            String template, ServiceEntity service, Map<String, Map<String, Object>> evidence) {
        String out =
                template.replace(
                        "{{ endpoint }}",
                        service.getHealthCheckTarget() == null
                                ? ""
                                : service.getHealthCheckTarget());
        for (Map.Entry<String, Map<String, Object>> ev : evidence.entrySet()) {
            for (Map.Entry<String, Object> field : ev.getValue().entrySet()) {
                String token = "{{ " + ev.getKey() + "." + field.getKey() + " }}";
                out =
                        out.replace(
                                token,
                                field.getValue() == null ? "" : String.valueOf(field.getValue()));
            }
        }
        return out;
    }

    private DiagnosticReport buildReportFromStored(
            IncidentEntity incident,
            ServiceEntity service,
            RunbookDefinition runbook,
            List<DiagnosticEvidenceEntity> stored) {
        List<DiagnosticItem> items = new ArrayList<>();
        Map<String, Object> rawSnapshots = new HashMap<>();
        for (DiagnosticEvidenceEntity e : stored) {
            if (e.getName().startsWith("snapshot-")) {
                rawSnapshots.put(e.getCollector(), e.getPayload());
                continue;
            }
            items.add(
                    new DiagnosticItem(
                            e.getId(),
                            e.getCollector(),
                            e.getName(),
                            e.getClassification(),
                            String.valueOf(e.getPayload().getOrDefault("text", "")),
                            String.valueOf(e.getPayload().getOrDefault("ruleId", "")),
                            String.valueOf(e.getPayload().getOrDefault("actionId", "")),
                            e.getCollectedAt()));
        }
        return new DiagnosticReport(
                incident.getId(),
                service.getServiceKey(),
                runbook == null ? null : runbook.id(),
                runbook == null ? "General diagnostics" : runbook.title(),
                runbook == null ? List.of() : runbook.checklist(),
                items,
                rawSnapshots);
    }

    public record DiagnosticFinding(
            String id,
            EvidenceClassification classification,
            String ruleId,
            String source,
            String text,
            Instant collectedAt) {}

    public record DiagnosticItem(
            UUID id,
            String source,
            String name,
            EvidenceClassification classification,
            String text,
            String ruleId,
            String suggestedActionId,
            Instant collectedAt) {}

    public record DiagnosticReport(
            UUID incidentId,
            String serviceKey,
            String runbookId,
            String runbookTitle,
            List<String> checklist,
            List<DiagnosticItem> items,
            Map<String, Object> snapshots) {}
}

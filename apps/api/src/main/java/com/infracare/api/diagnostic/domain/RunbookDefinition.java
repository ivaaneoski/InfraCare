package com.infracare.api.diagnostic.domain;

import com.infracare.contracts.EvidenceClassification;
import com.infracare.contracts.ServiceType;
import java.util.List;

public record RunbookDefinition(
        String id,
        String title,
        AppliesTo appliesTo,
        List<EvidenceSpec> evidence,
        List<FindingRule> findings,
        List<SuggestionRule> suggestions,
        List<String> checklist) {

    public record AppliesTo(List<String> alertNames, List<ServiceType> serviceTypes) {}

    public record EvidenceSpec(String id, String collector, String query, String field) {}

    public record ConditionSpec(
            String evidence, String field, Object equals, List<String> in, Double gt) {}

    public record FindingRule(
            String id,
            EvidenceClassification classification,
            String ruleId,
            ConditionSpec when,
            String text) {}

    public record SuggestionRule(
            String id,
            EvidenceClassification classification,
            List<String> requires,
            List<String> unless,
            String actionId,
            String text) {}
}

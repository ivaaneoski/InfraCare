package com.infracare.api.maintenance.domain;

import com.infracare.api.common.domain.InfraCareProperties;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AlertmanagerClient {

    private static final Logger log = LoggerFactory.getLogger(AlertmanagerClient.class);

    private final RestClient restClient;
    private final String baseUrl;

    public AlertmanagerClient(InfraCareProperties properties) {
        this.baseUrl =
                properties.alertmanager() != null && properties.alertmanager().baseUrl() != null
                        ? properties.alertmanager().baseUrl()
                        : "http://alertmanager:9093";
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(2000);
        rf.setReadTimeout(3000);
        this.restClient = RestClient.builder().requestFactory(rf).baseUrl(this.baseUrl).build();
    }

    public Optional<String> createSilence(
            String customerKey,
            String serviceKey,
            Instant startsAt,
            Instant endsAt,
            String createdBy,
            String comment) {
        try {
            List<Map<String, Object>> matchers = new ArrayList<>();
            matchers.add(
                    Map.of(
                            "name",
                            "customer",
                            "value",
                            customerKey,
                            "isRegex",
                            false,
                            "isEqual",
                            true));
            if (serviceKey != null && !serviceKey.isBlank()) {
                matchers.add(
                        Map.of(
                                "name",
                                "service",
                                "value",
                                serviceKey,
                                "isRegex",
                                false,
                                "isEqual",
                                true));
            }
            Map<String, Object> body =
                    Map.of(
                            "matchers",
                            matchers,
                            "startsAt",
                            startsAt.toString(),
                            "endsAt",
                            endsAt.toString(),
                            "createdBy",
                            createdBy,
                            "comment",
                            comment);
            Map<?, ?> response =
                    restClient
                            .post()
                            .uri("/api/v2/silences")
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(body)
                            .retrieve()
                            .body(Map.class);
            if (response != null && response.get("silenceID") != null) {
                return Optional.of(response.get("silenceID").toString());
            }
        } catch (Exception ex) {
            log.warn("Could not create Alertmanager silence at {}: {}", baseUrl, ex.getMessage());
        }
        return Optional.empty();
    }

    public void deleteSilence(String silenceId) {
        if (silenceId == null || silenceId.isBlank()) {
            return;
        }
        try {
            restClient
                    .delete()
                    .uri("/api/v2/silence/{id}", silenceId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Could not delete Alertmanager silence {}: {}", silenceId, ex.getMessage());
        }
    }

    public boolean isHealthy() {
        try {
            var res = restClient.get().uri("/-/ready").retrieve().toBodilessEntity();
            return res.getStatusCode().is2xxSuccessful();
        } catch (Exception ex) {
            return false;
        }
    }
}

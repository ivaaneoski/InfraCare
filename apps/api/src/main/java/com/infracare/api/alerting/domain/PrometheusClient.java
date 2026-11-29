package com.infracare.api.alerting.domain;

import com.infracare.api.common.domain.InfraCareProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class PrometheusClient {

    private static final Logger log = LoggerFactory.getLogger(PrometheusClient.class);

    private final RestClient restClient;
    private final Clock clock;
    private final Map<String, CachedQuery> cache = new ConcurrentHashMap<>();

    public PrometheusClient(InfraCareProperties properties, Clock clock) {
        this.clock = clock;
        String baseUrl =
                properties.prometheus() != null && properties.prometheus().baseUrl() != null
                        ? properties.prometheus().baseUrl()
                        : "http://prometheus:9090";
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(2000);
        rf.setReadTimeout(3000);
        this.restClient = RestClient.builder().requestFactory(rf).baseUrl(baseUrl).build();
    }

    public boolean isHealthy() {
        try {
            var resp = restClient.get().uri("/-/ready").retrieve().toBodilessEntity();
            return resp.getStatusCode().is2xxSuccessful();
        } catch (Exception ex) {
            return false;
        }
    }

    public List<VectorSample> queryVector(String promQl) {
        Instant now = clock.instant();
        CachedQuery cached = cache.get(promQl);
        if (cached != null && now.isBefore(cached.expiresAt())) {
            return cached.samples();
        }
        try {
            Map<?, ?> body =
                    restClient
                            .get()
                            .uri(
                                    uriBuilder ->
                                            uriBuilder
                                                    .path("/api/v1/query")
                                                    .queryParam("query", promQl)
                                                    .build())
                            .retrieve()
                            .body(Map.class);
            List<VectorSample> samples = parseVectorResponse(body);
            cache.put(promQl, new CachedQuery(samples, now.plusSeconds(15)));
            return samples;
        } catch (Exception ex) {
            log.warn("Prometheus query failed for '{}': {}", promQl, ex.getMessage());
            return List.of();
        }
    }

    public Optional<Double> querySingleScalar(String promQl) {
        List<VectorSample> samples = queryVector(promQl);
        if (samples.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(samples.get(0).value());
    }

    @SuppressWarnings("unchecked")
    private List<VectorSample> parseVectorResponse(Map<?, ?> body) {
        if (body == null || !"success".equals(body.get("status"))) {
            return List.of();
        }
        Object dataObj = body.get("data");
        if (!(dataObj instanceof Map<?, ?> data)) {
            return List.of();
        }
        Object resultObj = data.get("result");
        if (!(resultObj instanceof List<?> results)) {
            return List.of();
        }
        List<VectorSample> out = new ArrayList<>();
        for (Object item : results) {
            if (!(item instanceof Map<?, ?> entry)) {
                continue;
            }
            Map<String, String> labels = new java.util.LinkedHashMap<>();
            if (entry.get("metric") instanceof Map<?, ?> metricMap) {
                for (Map.Entry<?, ?> me : metricMap.entrySet()) {
                    if (me.getKey() != null && me.getValue() != null) {
                        labels.put(me.getKey().toString(), me.getValue().toString());
                    }
                }
            }
            if (entry.get("value") instanceof List<?> valList && valList.size() >= 2) {
                try {
                    double v = Double.parseDouble(valList.get(1).toString());
                    out.add(new VectorSample(labels, v));
                } catch (NumberFormatException ignored) {
                    // skip NaN / non-numeric
                }
            }
        }
        return out;
    }

    public record VectorSample(Map<String, String> labels, double value) {}

    private record CachedQuery(List<VectorSample> samples, Instant expiresAt) {}
}

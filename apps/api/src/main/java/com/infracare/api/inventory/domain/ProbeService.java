package com.infracare.api.inventory.domain;

import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.contracts.HealthCheckType;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class ProbeService {

    private final InventoryService inventoryService;
    private final RestClient restClient;

    public ProbeService(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(3000);
        rf.setReadTimeout(5000);
        this.restClient = RestClient.builder().requestFactory(rf).build();
    }

    public ProbeResult check(ServiceEntity service) {
        if (service.getHealthCheckType() == HealthCheckType.NONE
                || service.getHealthCheckTarget() == null
                || service.getHealthCheckTarget().isBlank()) {
            return new ProbeResult(false, false, null, 0L, "No health check configured");
        }
        try {
            inventoryService.validateHealthCheckTarget(
                    service.getHealthCheckType(), service.getHealthCheckTarget());
        } catch (Exception ex) {
            return new ProbeResult(true, false, null, 0L, ex.getMessage());
        }

        long startNs = System.nanoTime();
        if (service.getHealthCheckType() == HealthCheckType.HTTP) {
            try {
                var resp =
                        restClient
                                .get()
                                .uri(service.getHealthCheckTarget())
                                .retrieve()
                                .toBodilessEntity();
                long ms = (System.nanoTime() - startNs) / 1_000_000L;
                int code = resp.getStatusCode().value();
                return new ProbeResult(
                        true, resp.getStatusCode().is2xxSuccessful(), code, ms, null);
            } catch (Exception ex) {
                long ms = (System.nanoTime() - startNs) / 1_000_000L;
                return new ProbeResult(true, false, null, ms, ex.getMessage());
            }
        }

        // TCP check
        try {
            URI uri = URI.create("tcp://" + service.getHealthCheckTarget().trim());
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(uri.getHost(), uri.getPort()), 3000);
            }
            long ms = (System.nanoTime() - startNs) / 1_000_000L;
            return new ProbeResult(true, true, null, ms, null);
        } catch (Exception ex) {
            long ms = (System.nanoTime() - startNs) / 1_000_000L;
            return new ProbeResult(true, false, null, ms, ex.getMessage());
        }
    }

    public record ProbeResult(
            boolean configured,
            boolean success,
            Integer statusCode,
            long latencyMs,
            String error) {}
}

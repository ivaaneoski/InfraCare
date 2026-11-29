package com.infracare.api.alerting.web;

import com.infracare.api.alerting.domain.AlertWebhookService;
import com.infracare.api.alerting.domain.PipelineWatchdogService;
import com.infracare.api.common.domain.DomainException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/webhooks/alertmanager")
public class AlertWebhookController {

    private static final int MAX_BODY_BYTES = 512 * 1024;

    private final AlertWebhookService webhookService;
    private final PipelineWatchdogService watchdogService;
    private final ObjectMapper objectMapper;

    public AlertWebhookController(
            AlertWebhookService webhookService,
            PipelineWatchdogService watchdogService,
            ObjectMapper objectMapper) {
        this.webhookService = webhookService;
        this.watchdogService = watchdogService;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    public AlertWebhookService.WebhookIngestSummary receive(HttpServletRequest request)
            throws IOException {
        long contentLength = request.getContentLengthLong();
        if (contentLength > MAX_BODY_BYTES) {
            throw new DomainException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    "PAYLOAD_TOO_LARGE",
                    "Webhook payload exceeds 512 KB limit");
        }
        byte[] raw = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (raw.length > MAX_BODY_BYTES) {
            throw new DomainException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    "PAYLOAD_TOO_LARGE",
                    "Webhook payload exceeds 512 KB limit");
        }
        AlertWebhookService.AlertmanagerPayload payload;
        try {
            payload = objectMapper.readValue(raw, AlertWebhookService.AlertmanagerPayload.class);
        } catch (Exception ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "MALFORMED_REQUEST",
                    "Malformed Alertmanager webhook JSON");
        }
        return webhookService.processPayload(payload);
    }

    @PostMapping("/heartbeat")
    public Map<String, Object> heartbeat() {
        Instant receivedAt = watchdogService.recordHeartbeat();
        return Map.of("status", "OK", "receivedAt", receivedAt.toString());
    }
}

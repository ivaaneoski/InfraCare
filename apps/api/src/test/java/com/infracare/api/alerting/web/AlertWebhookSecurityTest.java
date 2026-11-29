package com.infracare.api.alerting.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.infracare.api.alerting.domain.AlertWebhookService;
import com.infracare.api.alerting.domain.PipelineWatchdogService;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.security.domain.SecurityConfig;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AlertWebhookController.class)
@Import(SecurityConfig.class)
@EnableConfigurationProperties(InfraCareProperties.class)
@TestPropertySource(
        properties = {
            "infracare.webhook.username=alertmanager",
            "infracare.webhook.password=secret-webhook-pw"
        })
class AlertWebhookSecurityTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AlertWebhookService webhookService;
    @MockitoBean private PipelineWatchdogService watchdogService;

    @Test
    void rejectsMissingOrInvalidBasicAuth() throws Exception {
        mockMvc.perform(
                        post("/api/v1/webhooks/alertmanager")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"version\":\"4\",\"alerts\":[]}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        post("/api/v1/webhooks/alertmanager")
                                .with(httpBasic("alertmanager", "wrong"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"version\":\"4\",\"alerts\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsOversizedOrMalformedPayload() throws Exception {
        byte[] oversized = new byte[513 * 1024];
        mockMvc.perform(
                        post("/api/v1/webhooks/alertmanager")
                                .with(httpBasic("alertmanager", "secret-webhook-pw"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(oversized))
                .andExpect(status().isContentTooLarge());

        mockMvc.perform(
                        post("/api/v1/webhooks/alertmanager")
                                .with(httpBasic("alertmanager", "secret-webhook-pw"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{bad json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void acceptsValidBasicAuthAndHeartbeat() throws Exception {
        when(webhookService.processPayload(any()))
                .thenReturn(new AlertWebhookService.WebhookIngestSummary(1, 0, 0));
        when(watchdogService.recordHeartbeat()).thenReturn(Instant.parse("2026-11-29T10:00:00Z"));

        mockMvc.perform(
                        post("/api/v1/webhooks/alertmanager")
                                .with(httpBasic("alertmanager", "secret-webhook-pw"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"version\":\"4\",\"alerts\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(1));

        mockMvc.perform(
                        post("/api/v1/webhooks/alertmanager/heartbeat")
                                .with(httpBasic("alertmanager", "secret-webhook-pw")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));
    }
}

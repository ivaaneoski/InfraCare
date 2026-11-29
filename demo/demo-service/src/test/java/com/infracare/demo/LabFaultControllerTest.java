package com.infracare.demo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {DemoController.class, LabFaultController.class})
@Import(LabFaultService.class)
@TestPropertySource(
        properties = {
            "demo.lab.enabled=true",
            "demo.lab.token=test-lab-token",
            "demo.service-name=nw-orders-api",
            "demo.customer-key=northwind"
        })
class LabFaultControllerTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void infoEndpointReturnsSampleData() throws Exception {
        mockMvc.perform(get("/api/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service").value("nw-orders-api"))
                .andExpect(jsonPath("$.sampleData").value(true));
    }

    @Test
    void labEndpointsRejectMissingOrWrongToken() throws Exception {
        mockMvc.perform(get("/lab/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/lab/status").header("X-Lab-Token", "wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void labEndpointsAllowValidTokenAndReset() throws Exception {
        mockMvc.perform(
                        post("/lab/error-rate")
                                .header("X-Lab-Token", "test-lab-token")
                                .contentType("application/json")
                                .content("{\"percent\":100,\"durationSeconds\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorRatePercent").value(100));

        mockMvc.perform(get("/api/info")).andExpect(status().isServiceUnavailable());

        mockMvc.perform(post("/lab/reset").header("X-Lab-Token", "test-lab-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorRatePercent").value(0));

        mockMvc.perform(get("/api/info")).andExpect(status().isOk());
    }
}

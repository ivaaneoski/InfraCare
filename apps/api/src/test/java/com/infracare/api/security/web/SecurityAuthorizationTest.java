package com.infracare.api.security.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.audit.web.AuditController;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.incident.web.IncidentController;
import com.infracare.api.incident.web.SlaPolicyController;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.inventory.web.CustomerController;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.api.security.domain.SecurityConfig;
import com.infracare.api.security.domain.UserService;
import com.infracare.api.security.persistence.AppUserEntity;
import com.infracare.contracts.Criticality;
import com.infracare.contracts.CustomerKind;
import com.infracare.contracts.CustomerStatus;
import com.infracare.contracts.HealthCheckType;
import com.infracare.contracts.IncidentSource;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Priority;
import com.infracare.contracts.Role;
import com.infracare.contracts.ServiceType;
import com.infracare.contracts.Severity;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = {
            IncidentController.class,
            CustomerController.class,
            AdminUserController.class,
            AuditController.class,
            SlaPolicyController.class
        })
@Import(SecurityConfig.class)
@EnableConfigurationProperties(InfraCareProperties.class)
class SecurityAuthorizationTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private IncidentService incidentService;
    @MockitoBean private InventoryService inventoryService;
    @MockitoBean private UserService userService;
    @MockitoBean private AuditService auditService;

    private InfraCareUserDetails principal(Role role) {
        return new InfraCareUserDetails(
                new AppUserEntity(
                        UUID.randomUUID(),
                        role.name().toLowerCase(),
                        "hash",
                        role.name(),
                        role.name().toLowerCase() + "@infracare.local",
                        role,
                        true,
                        Instant.now()));
    }

    @Test
    void anonymousRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/v1/incidents")).andExpect(status().isUnauthorized());
        mockMvc.perform(
                        post("/api/v1/customers")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void mutatingEndpointsRequireCsrfToken() throws Exception {
        mockMvc.perform(
                        post("/api/v1/customers")
                                .with(user(principal(Role.ADMIN)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"customerKey\":\"acme\",\"name\":\"Acme\",\"kind\":\"CUSTOMER\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void enforcesRoleHierarchyOnEndpoints() throws Exception {
        UUID custId = UUID.randomUUID();
        UUID svcId = UUID.randomUUID();
        UUID incId = UUID.randomUUID();
        CustomerEntity cust =
                new CustomerEntity(
                        custId,
                        "northwind",
                        "Northwind",
                        null,
                        CustomerKind.CUSTOMER,
                        CustomerStatus.ACTIVE,
                        true,
                        Instant.now());
        ServiceEntity svc =
                new ServiceEntity(
                        svcId,
                        custId,
                        null,
                        "nw-storefront",
                        "Storefront",
                        ServiceType.WEB,
                        "demo",
                        null,
                        HealthCheckType.HTTP,
                        "http://nw-storefront:8080/healthz",
                        null,
                        Criticality.HIGH,
                        null,
                        List.of(),
                        null,
                        "ACTIVE",
                        Instant.now());
        IncidentEntity inc =
                new IncidentEntity(
                        incId,
                        "INC-0001",
                        custId,
                        svcId,
                        "Outage",
                        null,
                        Severity.HIGH,
                        Priority.P2,
                        IncidentStatus.OPEN,
                        IncidentSource.MANUAL,
                        null,
                        null,
                        "e.eng",
                        Instant.now(),
                        Instant.now().plusSeconds(600),
                        Instant.now().plusSeconds(3600),
                        Map.of(),
                        Instant.now());

        when(inventoryService.requireCustomer(custId)).thenReturn(cust);
        when(inventoryService.requireService(svcId)).thenReturn(svc);
        when(incidentService.search(any(), any())).thenReturn(new PageImpl<>(List.of(inc)));
        when(incidentService.acknowledge(any(), any(), any())).thenReturn(inc);
        when(incidentService.evaluateSla(any()))
                .thenReturn(
                        new com.infracare.api.incident.domain.SlaCalculator.SlaStatus(
                                com.infracare.api.incident.domain.SlaCalculator.SlaState.ON_TRACK,
                                500,
                                com.infracare.api.incident.domain.SlaCalculator.SlaState.ON_TRACK,
                                3000));

        // VIEWER can read incidents, cannot acknowledge
        mockMvc.perform(get("/api/v1/incidents").with(user(principal(Role.VIEWER))))
                .andExpect(status().isOk());
        mockMvc.perform(
                        post("/api/v1/incidents/" + incId + "/acknowledge")
                                .with(csrf())
                                .with(user(principal(Role.VIEWER))))
                .andExpect(status().isForbidden());

        // ENGINEER can acknowledge, cannot update SLA policy or access ADMIN audit
        mockMvc.perform(
                        post("/api/v1/incidents/" + incId + "/acknowledge")
                                .with(csrf())
                                .with(user(principal(Role.ENGINEER))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/audit").with(user(principal(Role.ENGINEER))))
                .andExpect(status().isForbidden());

        // ADMIN can access audit and create customer
        when(auditService.search(any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of()));
        mockMvc.perform(get("/api/v1/audit").with(user(principal(Role.ADMIN))))
                .andExpect(status().isOk());
    }
}

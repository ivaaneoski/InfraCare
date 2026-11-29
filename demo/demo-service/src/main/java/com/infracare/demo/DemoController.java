package com.infracare.demo;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class DemoController {

    private final String serviceName;
    private final String customerKey;
    private final LabFaultService labFaultService;
    private final ObjectProvider<DataSource> dataSourceProvider;

    public DemoController(
            @Value("${demo.service-name:demo-service}") String serviceName,
            @Value("${demo.customer-key:demo}") String customerKey,
            LabFaultService labFaultService,
            ObjectProvider<DataSource> dataSourceProvider) {
        this.serviceName = serviceName;
        this.customerKey = customerKey;
        this.labFaultService = labFaultService;
        this.dataSourceProvider = dataSourceProvider;
    }

    @GetMapping("/info")
    public Map<String, Object> info() {
        labFaultService.applyFaultsForRequest();
        return Map.of(
                "service",
                serviceName,
                "customer",
                customerKey,
                "sampleData",
                true,
                "timestamp",
                Instant.now().toString());
    }

    @GetMapping("/orders")
    public Map<String, Object> orders() {
        labFaultService.applyFaultsForRequest();
        String dbStatus = "not-configured";
        DataSource ds = dataSourceProvider.getIfAvailable();
        if (ds != null) {
            Integer one = new JdbcTemplate(ds).queryForObject("SELECT 1", Integer.class);
            dbStatus = (one != null && one == 1) ? "connected" : "unknown";
        }
        return Map.of(
                "service",
                serviceName,
                "dbStatus",
                dbStatus,
                "sampleOrders",
                List.of(
                        Map.of("id", "ORD-1001", "status", "SHIPPED"),
                        Map.of("id", "ORD-1002", "status", "PROCESSING")));
    }

    @GetMapping("/tracking")
    public Map<String, Object> tracking() {
        labFaultService.applyFaultsForRequest();
        return Map.of(
                "service",
                serviceName,
                "sampleShipments",
                List.of(
                        Map.of("trackingId", "GX-9001", "state", "IN_TRANSIT"),
                        Map.of("trackingId", "GX-9002", "state", "DELIVERED")));
    }

    @ExceptionHandler(LabFaultService.SimulatedFailureException.class)
    public ResponseEntity<Map<String, Object>> handleSimulatedFailure(
            LabFaultService.SimulatedFailureException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", ex.getMessage(), "service", serviceName));
    }
}

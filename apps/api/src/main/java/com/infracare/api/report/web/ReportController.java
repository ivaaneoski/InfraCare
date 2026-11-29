package com.infracare.api.report.web;

import com.infracare.api.alerting.web.MonitoringController;
import com.infracare.api.report.domain.ReportService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReportController {

    private final ReportService reportService;
    private final MonitoringController monitoringController;

    public ReportController(
            ReportService reportService, MonitoringController monitoringController) {
        this.reportService = reportService;
        this.monitoringController = monitoringController;
    }

    @GetMapping("/reports/incident-summary")
    public ReportService.IncidentSummaryReport incidentSummary(
            @RequestParam(required = false) UUID customerId,
            @RequestParam(defaultValue = "30") int days) {
        return reportService.incidentSummary(customerId, days);
    }

    @GetMapping("/reports/recovery-summary")
    public ReportService.RecoverySummaryReport recoverySummary(
            @RequestParam(defaultValue = "30") int days) {
        return reportService.recoverySummary(days);
    }

    @GetMapping("/reports/customer-health")
    public MonitoringController.MonitoringSummaryDto customerHealth() {
        return monitoringController.monitoringSummary();
    }

    @GetMapping("/reports/noisy-alerts")
    public ResponseEntity<?> noisyAlerts(
            @RequestParam(defaultValue = "30") int days,
            @RequestParam(required = false) String format) {
        List<ReportService.NoisyAlertItem> items = reportService.noisyAlerts(days);
        if ("csv".equalsIgnoreCase(format)) {
            StringBuilder csv = new StringBuilder("alertName,totalEvents,affectedServices\n");
            for (ReportService.NoisyAlertItem item : items) {
                csv.append(escapeCsv(item.alertName()))
                        .append(',')
                        .append(item.totalEvents())
                        .append(',')
                        .append(item.affectedServices())
                        .append('\n');
            }
            return csvResponse("noisy-alerts.csv", csv.toString());
        }
        return ResponseEntity.ok(items);
    }

    @GetMapping({"/reports/availability", "/reports/slo"})
    public ResponseEntity<?> availability(
            @RequestParam(required = false) UUID customerId,
            @RequestParam(defaultValue = "7d") String window,
            @RequestParam(required = false) String format) {
        ReportService.AvailabilityReport report =
                reportService.availabilityReport(customerId, window);
        if ("csv".equalsIgnoreCase(format)) {
            StringBuilder csv =
                    new StringBuilder(
                            "customerKey,serviceKey,serviceName,availabilityPercent,dataHoursAvailable,sloTargetPercent,errorBudgetRemainingPercent,sloStatus\n");
            for (ReportService.ServiceAvailabilityItem s : report.services()) {
                csv.append(escapeCsv(s.customerKey()))
                        .append(',')
                        .append(escapeCsv(s.serviceKey()))
                        .append(',')
                        .append(escapeCsv(s.serviceName()))
                        .append(',')
                        .append(s.availabilityPercent() == null ? "" : s.availabilityPercent())
                        .append(',')
                        .append(s.dataHoursAvailable())
                        .append(',')
                        .append(s.sloTargetPercent() == null ? "" : s.sloTargetPercent())
                        .append(',')
                        .append(
                                s.errorBudgetRemainingPercent() == null
                                        ? ""
                                        : s.errorBudgetRemainingPercent())
                        .append(',')
                        .append(s.sloStatus())
                        .append('\n');
            }
            return csvResponse("availability-" + report.window() + ".csv", csv.toString());
        }
        return ResponseEntity.ok(report);
    }

    @GetMapping("/services/{id}/availability")
    public ReportService.ServiceAvailabilityItem serviceAvailability(
            @PathVariable UUID id, @RequestParam(defaultValue = "7d") String window) {
        return reportService.serviceAvailability(id, window);
    }

    private ResponseEntity<String> csvResponse(String filename, String content) {
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(content);
    }

    private String escapeCsv(String v) {
        if (v == null) {
            return "";
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}

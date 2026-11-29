package com.infracare.demo;

import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/lab")
@ConditionalOnProperty(name = "demo.lab.enabled", havingValue = "true")
public class LabFaultController {

    private final LabFaultService labFaultService;

    public LabFaultController(LabFaultService labFaultService) {
        this.labFaultService = labFaultService;
    }

    @GetMapping("/status")
    public ResponseEntity<?> status(
            @RequestHeader(value = "X-Lab-Token", required = false) String token) {
        if (!labFaultService.isTokenValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid lab token"));
        }
        return ResponseEntity.ok(labFaultService.status());
    }

    @PostMapping("/cpu-burn")
    public ResponseEntity<?> cpuBurn(
            @RequestHeader(value = "X-Lab-Token", required = false) String token,
            @RequestBody(required = false) CpuBurnRequest body) {
        if (!labFaultService.isTokenValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid lab token"));
        }
        int duration = body != null && body.durationSeconds() != null ? body.durationSeconds() : 60;
        int threads = body != null && body.threads() != null ? body.threads() : 2;
        return ResponseEntity.ok(labFaultService.startCpuBurn(duration, threads));
    }

    @PostMapping("/latency")
    public ResponseEntity<?> latency(
            @RequestHeader(value = "X-Lab-Token", required = false) String token,
            @RequestBody(required = false) LatencyRequest body) {
        if (!labFaultService.isTokenValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid lab token"));
        }
        int delayMs = body != null && body.delayMs() != null ? body.delayMs() : 1500;
        int duration = body != null && body.durationSeconds() != null ? body.durationSeconds() : 90;
        return ResponseEntity.ok(labFaultService.startLatency(delayMs, duration));
    }

    @PostMapping("/error-rate")
    public ResponseEntity<?> errorRate(
            @RequestHeader(value = "X-Lab-Token", required = false) String token,
            @RequestBody(required = false) ErrorRateRequest body) {
        if (!labFaultService.isTokenValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid lab token"));
        }
        int percent = body != null && body.percent() != null ? body.percent() : 50;
        int duration = body != null && body.durationSeconds() != null ? body.durationSeconds() : 90;
        return ResponseEntity.ok(labFaultService.startErrorRate(percent, duration));
    }

    @PostMapping("/reset")
    public ResponseEntity<?> reset(
            @RequestHeader(value = "X-Lab-Token", required = false) String token) {
        if (!labFaultService.isTokenValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid lab token"));
        }
        return ResponseEntity.ok(labFaultService.reset());
    }

    public record CpuBurnRequest(Integer durationSeconds, Integer threads) {}

    public record LatencyRequest(Integer delayMs, Integer durationSeconds) {}

    public record ErrorRateRequest(Integer percent, Integer durationSeconds) {}
}

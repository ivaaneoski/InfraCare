package com.infracare.demo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LabFaultService {

    private static final int MAX_DURATION_SECONDS = 120;
    private static final int MAX_CPU_THREADS = 2;
    private static final int MAX_LATENCY_MS = 5000;

    private final boolean labEnabled;
    private final String labToken;

    private volatile Instant cpuBurnUntil = Instant.EPOCH;
    private final List<Thread> cpuThreads = new ArrayList<>();

    private final AtomicInteger latencyMs = new AtomicInteger(0);
    private volatile Instant latencyUntil = Instant.EPOCH;

    private final AtomicInteger errorRatePercent = new AtomicInteger(0);
    private volatile Instant errorRateUntil = Instant.EPOCH;
    private final AtomicLong simulatedRequests = new AtomicLong(0);

    public LabFaultService(
            @Value("${demo.lab.enabled:false}") boolean labEnabled,
            @Value("${demo.lab.token:}") String labToken) {
        this.labEnabled = labEnabled;
        this.labToken = labToken == null ? "" : labToken;
    }

    public boolean isLabEnabled() {
        return labEnabled;
    }

    public boolean isTokenValid(String candidate) {
        if (labToken.isBlank() || candidate == null) {
            return false;
        }
        return MessageDigest.isEqual(
                labToken.getBytes(StandardCharsets.UTF_8),
                candidate.getBytes(StandardCharsets.UTF_8));
    }

    public synchronized StatusSnapshot startCpuBurn(int durationSeconds, int threads) {
        int boundedDuration = Math.max(5, Math.min(durationSeconds, MAX_DURATION_SECONDS));
        int boundedThreads = Math.max(1, Math.min(threads, MAX_CPU_THREADS));
        stopCpuThreads();
        cpuBurnUntil = Instant.now().plusSeconds(boundedDuration);
        for (int i = 0; i < boundedThreads; i++) {
            Thread t =
                    new Thread(
                            () -> {
                                double x = 1.0001d;
                                while (!Thread.currentThread().isInterrupted()
                                        && Instant.now().isBefore(cpuBurnUntil)) {
                                    x = Math.sin(x) * Math.cos(x) + 1.0001d;
                                    if (Double.isNaN(x)) {
                                        x = 1.0001d;
                                    }
                                }
                            },
                            "lab-cpu-burn-" + i);
            t.setDaemon(true);
            t.start();
            cpuThreads.add(t);
        }
        return status();
    }

    public StatusSnapshot startLatency(int delayMs, int durationSeconds) {
        int boundedDelay = Math.max(0, Math.min(delayMs, MAX_LATENCY_MS));
        int boundedDuration = Math.max(5, Math.min(durationSeconds, MAX_DURATION_SECONDS));
        latencyMs.set(boundedDelay);
        latencyUntil = Instant.now().plusSeconds(boundedDuration);
        return status();
    }

    public StatusSnapshot startErrorRate(int percent, int durationSeconds) {
        int boundedPercent = Math.max(0, Math.min(percent, 100));
        int boundedDuration = Math.max(5, Math.min(durationSeconds, MAX_DURATION_SECONDS));
        errorRatePercent.set(boundedPercent);
        errorRateUntil = Instant.now().plusSeconds(boundedDuration);
        return status();
    }

    public synchronized StatusSnapshot reset() {
        cpuBurnUntil = Instant.EPOCH;
        stopCpuThreads();
        latencyMs.set(0);
        latencyUntil = Instant.EPOCH;
        errorRatePercent.set(0);
        errorRateUntil = Instant.EPOCH;
        return status();
    }

    public StatusSnapshot status() {
        Instant now = Instant.now();
        boolean cpuActive = now.isBefore(cpuBurnUntil);
        boolean latencyActive = now.isBefore(latencyUntil) && latencyMs.get() > 0;
        boolean errorActive = now.isBefore(errorRateUntil) && errorRatePercent.get() > 0;
        return new StatusSnapshot(
                labEnabled,
                cpuActive,
                cpuActive ? cpuBurnUntil : null,
                latencyActive ? latencyMs.get() : 0,
                latencyActive ? latencyUntil : null,
                errorActive ? errorRatePercent.get() : 0,
                errorActive ? errorRateUntil : null,
                simulatedRequests.get());
    }

    public void applyFaultsForRequest() {
        simulatedRequests.incrementAndGet();
        Instant now = Instant.now();
        if (now.isBefore(latencyUntil)) {
            int delay = latencyMs.get();
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
        if (now.isBefore(errorRateUntil)) {
            int pct = errorRatePercent.get();
            if (pct > 0 && ThreadLocalRandom.current().nextInt(100) < pct) {
                throw new SimulatedFailureException("Simulated lab error injection active");
            }
        }
    }

    private void stopCpuThreads() {
        for (Thread t : cpuThreads) {
            t.interrupt();
        }
        cpuThreads.clear();
    }

    public record StatusSnapshot(
            boolean labEnabled,
            boolean cpuBurnActive,
            Instant cpuBurnUntil,
            int latencyMs,
            Instant latencyUntil,
            int errorRatePercent,
            Instant errorRateUntil,
            long requestsServed) {}

    public static class SimulatedFailureException extends RuntimeException {
        public SimulatedFailureException(String message) {
            super(message);
        }
    }
}

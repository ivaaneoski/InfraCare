package com.infracare.contracts;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

public final class AuditHashCalculator {

    public static final String GENESIS_HASH = "GENESIS";
    public static final long ADVISORY_LOCK_KEY = 748291L;

    private AuditHashCalculator() {}

    public static String computeHash(
            String prevHash,
            Instant occurredAt,
            ActorType actorType,
            String actorId,
            String eventType,
            String entityType,
            String entityId,
            String incidentId,
            String requestId,
            String canonicalDetailsJson) {
        String prev = (prevHash == null || prevHash.isBlank()) ? GENESIS_HASH : prevHash;
        String payload =
                String.join(
                        "|",
                        prev,
                        occurredAt == null ? "" : occurredAt.toString(),
                        actorType == null ? "" : actorType.name(),
                        safe(actorId),
                        safe(eventType),
                        safe(entityType),
                        safe(entityId),
                        safe(incidentId),
                        safe(requestId),
                        canonicalDetailsJson == null ? "{}" : canonicalDetailsJson);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public static String canonicalizeFlatMap(Map<String, ?> details) {
        if (details == null || details.isEmpty()) {
            return "{}";
        }
        TreeMap<String, Object> sorted = new TreeMap<>();
        for (Map.Entry<String, ?> e : details.entrySet()) {
            if (e.getKey() != null) {
                sorted.put(e.getKey(), e.getValue());
            }
        }
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : sorted.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"').append(escape(e.getKey())).append('"').append(':');
            Object v = e.getValue();
            if (v == null) {
                sb.append("null");
            } else if (v instanceof Number || v instanceof Boolean) {
                sb.append(v);
            } else {
                sb.append('"').append(escape(v.toString())).append('"');
            }
        }
        sb.append('}');
        return sb.toString();
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}

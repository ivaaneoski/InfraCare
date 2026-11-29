package com.infracare.api.diagnostic.domain;

import java.util.List;
import java.util.regex.Pattern;

public final class LogRedactor {

    private static final List<Pattern> SECRET_PATTERNS =
            List.of(
                    // Bearer / Basic Authorization headers
                    Pattern.compile(
                            "(?i)(Authorization\\s*[:=]\\s*(?:Bearer|Basic)\\s+)[^\\s,;\"']+"),
                    // URL credentials user:password@host
                    Pattern.compile("([a-zA-Z][a-zA-Z0-9+.-]*://[^\\s:/@]+:)[^\\s/@]+(@)"),
                    // Key-value secrets: password=..., token=..., secret=..., api_key=...,
                    // passwd=...
                    Pattern.compile(
                            "(?i)((?:password|passwd|pwd|secret|token|api[_-]?key|access[_-]?key|client[_-]?secret)\\s*[:=]\\s*[\"']?)[^\\s,;\"'&]+"));

    private LogRedactor() {}

    public static String redact(String raw) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        String result = SECRET_PATTERNS.get(0).matcher(raw).replaceAll("$1[REDACTED]");
        result = SECRET_PATTERNS.get(1).matcher(result).replaceAll("$1[REDACTED]$2");
        result = SECRET_PATTERNS.get(2).matcher(result).replaceAll("$1[REDACTED]");
        return result;
    }
}

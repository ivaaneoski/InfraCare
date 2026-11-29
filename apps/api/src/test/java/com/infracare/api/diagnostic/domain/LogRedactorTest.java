package com.infracare.api.diagnostic.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LogRedactorTest {

    @Test
    void redactsSecretsTokensHeadersAndJdbcPasswords() {
        String raw =
                """
                INFO Connecting to jdbc:postgresql://orders_app:SuperSecretPass123@nw-orders-db:5432/orders
                DEBUG Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig
                WARN Basic auth header Authorization: Basic dXNlcjpwYXNz
                ERROR Config password=mySecretValue1 token=tok_abc_123 api_key="key-999"
                """;

        String redacted = LogRedactor.redact(raw);

        assertThat(redacted).doesNotContain("SuperSecretPass123");
        assertThat(redacted).doesNotContain("eyJhbGciOiJIUzI1NiJ9");
        assertThat(redacted).doesNotContain("dXNlcjpwYXNz");
        assertThat(redacted).doesNotContain("mySecretValue1");
        assertThat(redacted).doesNotContain("tok_abc_123");
        assertThat(redacted).doesNotContain("key-999");
        assertThat(redacted).contains("[REDACTED]");
    }

    @Test
    void preservesNormalOperationalLogLines() {
        String raw =
                "2026-11-29T10:42:00Z INFO nw-orders-api Started DemoServiceApplication in 1.84 seconds (HTTP 200 OK)";
        assertThat(LogRedactor.redact(raw)).isEqualTo(raw);
    }
}

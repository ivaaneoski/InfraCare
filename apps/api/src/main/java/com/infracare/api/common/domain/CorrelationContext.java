package com.infracare.api.common.domain;

public final class CorrelationContext {
    public static final String HEADER_NAME = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    private CorrelationContext() {}
}

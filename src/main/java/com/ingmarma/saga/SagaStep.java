package com.ingmarma.saga;

public record SagaStep(
    String stepName,
    String status,
    long durationMs,
    String detail
) {}
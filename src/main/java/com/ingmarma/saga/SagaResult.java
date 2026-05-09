package com.ingmarma.saga;

import java.util.List;

public record SagaResult(
    String orderId,
    String finalStatus,
    long totalDurationMs,
    int stepsExecuted,
    int stepsCompensated,
    List<SagaStep> steps
) {}

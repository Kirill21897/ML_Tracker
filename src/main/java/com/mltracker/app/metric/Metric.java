package com.mltracker.app.metric;

import java.time.Instant;

public record Metric(
        long runId,
        String name,
        double value,
        long step,
        Instant createdAt
) {
}
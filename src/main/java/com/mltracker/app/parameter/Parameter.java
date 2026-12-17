package com.mltracker.app.parameter;

import java.time.Instant;

public record Parameter(
    long runId,
    String name,
    String value,
    Instant createdAt
) {}
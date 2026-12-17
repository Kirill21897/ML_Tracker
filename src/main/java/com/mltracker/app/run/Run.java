package com.mltracker.app.run;

import java.time.Instant;

public record Run(
    long id,
    long experimentId,
    String name,
    RunStatus status,
    Instant startedAt,
    Instant endedAt
) {}
package com.mltracker.app.experiment;

import java.time.Instant;

public record Experiment(
    long id,
    long userId,
    String name,
    String description,
    Instant createdAt,
    Instant updatedAt
) {}
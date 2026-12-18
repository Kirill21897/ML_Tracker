package com.mltracker.app.artifact;

import java.time.Instant;
import java.util.UUID;

public record Artifact(
        UUID id,
        long runId,
        String fileName,
        long sizeBytes,
        Instant createdAt
) {
}
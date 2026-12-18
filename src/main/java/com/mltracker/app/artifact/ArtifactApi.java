package com.mltracker.app.artifact;

import java.util.List;
import java.util.UUID;

public interface ArtifactApi {

    List<Artifact> getArtifacts(long userId, long runId);

    Artifact getArtifact(
            long userId,
            long runId,
            UUID artifactId
    );
}
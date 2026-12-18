package com.mltracker.app.artifact;

public class ArtifactNotFoundException
        extends RuntimeException {

    public ArtifactNotFoundException() {
        super("Artifact not found");
    }
}
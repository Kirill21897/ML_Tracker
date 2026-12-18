package com.mltracker.app.artifact;

public class ArtifactConflictException
        extends RuntimeException {

    public ArtifactConflictException(String message) {
        super(message);
    }
}
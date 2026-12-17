package com.mltracker.app.experiment;

public class ExperimentNameConflictException
        extends RuntimeException {

    public ExperimentNameConflictException() {
        super("Experiment name already exists");
    }
}
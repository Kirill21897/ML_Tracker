package com.mltracker.app.experiment;

public class ExperimentNotFoundException
        extends RuntimeException {

    public ExperimentNotFoundException() {
        super("Experiment not found");
    }
}
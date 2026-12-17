package com.mltracker.app.experiment;

public interface ExperimentApi {

    Experiment getExperiment(
        long userId,
        long experimentId
    );

    default void requireAccess(
            long userId,
            long experimentId) {

        getExperiment(userId, experimentId);
    }
}
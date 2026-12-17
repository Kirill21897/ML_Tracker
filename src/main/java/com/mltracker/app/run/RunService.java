package com.mltracker.app.run;

import com.mltracker.app.experiment.ExperimentApi;
import com.mltracker.app.experiment.ExperimentNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.transaction.annotation.Propagation;

import java.util.List;

@Service
public class RunService implements RunApi {

    private final RunRepository repository;
    private final ExperimentApi experimentApi;

    RunService(
            RunRepository repository,
            ExperimentApi experimentApi) {

        this.repository = repository;
        this.experimentApi = experimentApi;
    }

    @Transactional
    public Run createRun(
            long userId,
            long experimentId,
            String name) {

        experimentApi.requireAccess(
            userId, experimentId
        );

        name = normalizeName(name);

        long runId = repository.insert(
            experimentId, name
        );

        return getRun(userId, runId);
    }

    @Override
    public Run getRun(long userId, long runId) {

        Run run = repository.findById(runId)
            .orElseThrow(RunNotFoundException::new);

        try {
            experimentApi.requireAccess(
                userId,
                run.experimentId()
            );
        } catch (ExperimentNotFoundException exception) {
            throw new RunNotFoundException();
        }

        return run;
    }

    @Override
    public List<Run> getRuns(
            long userId,
            long experimentId) {

        experimentApi.requireAccess(
            userId, experimentId
        );

        return repository.findAllByExperimentId(
            experimentId
        );
    }

    @Transactional
    public Run updateStatus(
            long userId,
            long runId,
            RunStatus targetStatus) {

        if (targetStatus == null) {
            throw new IllegalArgumentException(
                "Run status is required"
            );
        }

        Run run = getRun(userId, runId);

        if (run.status() == targetStatus) {
            return run;
        }

        if (run.status().isTerminal()) {
            throw new RunStatusConflictException();
        }

        int updated = repository.updateStatus(
            runId, targetStatus
        );

        Run actualRun = getRun(userId, runId);

        if (updated == 0
                && actualRun.status() != targetStatus) {

            throw new RunStatusConflictException();
        }

        return actualRun;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Run lockRun(long userId, long runId) {

        getRun(userId, runId);

        return repository.findByIdForUpdate(runId)
            .orElseThrow(RunNotFoundException::new);
    }

    private String normalizeName(String name) {

        if (name == null
                || name.isBlank()
                || name.strip().length() > 128) {

            throw new IllegalArgumentException(
                "Invalid run name"
            );
        }

        return name.strip();
    }
}
package com.mltracker.app.parameter;

import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunApi;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class ParameterService implements ParameterApi {

    private final ParameterRepository repository;
    private final RunApi runApi;

    ParameterService(
            ParameterRepository repository,
            RunApi runApi) {

        this.repository = repository;
        this.runApi = runApi;
    }

    @Transactional
    public void logParameter(
            long userId,
            long runId,
            String name,
            String value) {

        name = normalizeName(name);
        validateValue(value);

        Run run = runApi.lockRun(userId, runId);

        Optional<Parameter> existing =
            repository.findByName(runId, name);

        if (existing.isPresent()) {

            if (existing.get().value().equals(value)) {
                return;
            }

            throw new ParameterConflictException(
                "Parameter value cannot be changed"
            );
        }

        if (run.status().isTerminal()) {

            throw new ParameterConflictException(
                "Cannot add parameters to a finished run"
            );
        }

        repository.insert(runId, name, value);
    }

    @Override
    public List<Parameter> getParameters(
            long userId,
            long runId) {

        runApi.requireAccess(userId, runId);

        return repository.findAllByRunId(runId);
    }

    private String normalizeName(String name) {

        if (name == null
                || name.isBlank()
                || name.strip().length() > 128) {

            throw new IllegalArgumentException(
                "Invalid parameter name"
            );
        }

        return name.strip();
    }

    private void validateValue(String value) {

        if (value == null || value.length() > 4096) {

            throw new IllegalArgumentException(
                "Invalid parameter value"
            );
        }
    }
}
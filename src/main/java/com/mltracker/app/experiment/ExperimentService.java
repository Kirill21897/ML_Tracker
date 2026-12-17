package com.mltracker.app.experiment;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ExperimentService implements ExperimentApi {

    private final ExperimentRepository repository;

    ExperimentService(ExperimentRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Experiment create(
            long userId,
            String name,
            String description) {

        name = normalizeName(name);
        description = normalizeDescription(description);

        try {
            repository.insert(userId, name, description);
        } catch (DuplicateKeyException exception) {
            throw new ExperimentNameConflictException();
        }

        return repository.findByName(userId, name)
            .orElseThrow();
    }

    public List<Experiment> getAll(long userId) {
        return repository.findAllByUserId(userId);
    }

    @Override
    public Experiment getExperiment(
            long userId,
            long experimentId) {

        return repository.findById(userId, experimentId)
            .orElseThrow(ExperimentNotFoundException::new);
    }

    @Transactional
    public Experiment update(
            long userId,
            long experimentId,
            String name,
            String description) {

        name = normalizeName(name);
        description = normalizeDescription(description);

        int updated;

        try {
            updated = repository.update(
                userId,
                experimentId,
                name,
                description
            );
        } catch (DuplicateKeyException exception) {
            throw new ExperimentNameConflictException();
        }

        if (updated == 0) {
            throw new ExperimentNotFoundException();
        }

        return getExperiment(userId, experimentId);
    }

    @Transactional
    public void delete(long userId, long experimentId) {

        int deleted = repository.delete(
            userId,
            experimentId
        );

        if (deleted == 0) {
            throw new ExperimentNotFoundException();
        }
    }

    private String normalizeName(String name) {

        if (name == null
                || name.isBlank()
                || name.strip().length() > 128) {

            throw new IllegalArgumentException(
                "Invalid experiment name"
            );
        }

        return name.strip();
    }

    private String normalizeDescription(String description) {

        if (description == null) {
            return "";
        }

        if (description.strip().length() > 2000) {
            throw new IllegalArgumentException(
                "Experiment description is too long"
            );
        }

        return description.strip();
    }
}
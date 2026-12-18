package com.mltracker.app.metric;

import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunApi;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class MetricService implements MetricApi {

    private final MetricRepository repository;
    private final RunApi runApi;

    public MetricService(
            MetricRepository repository,
            RunApi runApi
    ) {
        this.repository = repository;
        this.runApi = runApi;
    }

    @Transactional
    public void logMetric(
            long userId,
            long runId,
            String name,
            double value,
            long step
    ) {
        String normalizedName = normalizeName(name);

        validateValue(value);
        validateStep(step);

        Run run = runApi.lockRun(userId, runId);

        Optional<Metric> existing = repository.findByNameAndStep(
                runId,
                normalizedName,
                step
        );

        if (existing.isPresent()) {
            if (existing.get().value() == value) {
                return;
            }

            throw new MetricConflictException(
                    "Metric value cannot be changed"
            );
        }

        if (run.status().isTerminal()) {
            throw new MetricConflictException(
                    "Cannot add metrics to a finished run"
            );
        }

        repository.insert(
                runId,
                normalizedName,
                value,
                step
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<Metric> getMetrics(
            long userId,
            long runId
    ) {
        runApi.requireAccess(userId, runId);

        return repository.findAllByRunId(runId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Metric> getMetricHistory(
            long userId,
            long runId,
            String name
    ) {
        runApi.requireAccess(userId, runId);

        return repository.findAllByName(
                runId,
                normalizeName(name)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<Metric> getLatestMetrics(
            long userId,
            long runId
    ) {
        runApi.requireAccess(userId, runId);

        return repository.findLatestByRunId(runId);
    }

    private String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "Metric name cannot be empty"
            );
        }

        String normalized = name.trim();

        if (normalized.length() > 128) {
            throw new IllegalArgumentException(
                    "Metric name is too long"
            );
        }

        return normalized;
    }

    private void validateValue(double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(
                    "Metric value must be finite"
            );
        }
    }

    private void validateStep(long step) {
        if (step < 0) {
            throw new IllegalArgumentException(
                    "Metric step cannot be negative"
            );
        }
    }
}
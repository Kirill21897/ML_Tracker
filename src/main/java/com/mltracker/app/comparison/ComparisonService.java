package com.mltracker.app.comparison;

import com.mltracker.app.comparison.dto.ComparisonResponse;
import com.mltracker.app.comparison.dto.MetricHistoryResponse;

import com.mltracker.app.metric.MetricApi;
import com.mltracker.app.parameter.ParameterApi;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunApi;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

@Service
public class ComparisonService {

    private static final int MIN_RUNS = 2;
    private static final int MAX_RUNS = 20;

    private final RunApi runApi;
    private final ParameterApi parameterApi;
    private final MetricApi metricApi;

    public ComparisonService(
            RunApi runApi,
            ParameterApi parameterApi,
            MetricApi metricApi
    ) {
        this.runApi = runApi;
        this.parameterApi = parameterApi;
        this.metricApi = metricApi;
    }

    @Transactional(readOnly = true)
    public ComparisonResponse compareRuns(
            long userId,
            List<Long> runIds,
            String metric,
            ComparisonDirection direction
    ) {
        validateRunIds(runIds);

        if ((metric == null) != (direction == null)) {
            throw new IllegalArgumentException(
                    "Metric and direction must be provided together"
            );
        }

        String rankingMetric = metric == null
                ? null
                : normalizeMetricName(metric);

        List<Run> runs = resolveRuns(userId, runIds);

        Set<String> parameterNames = new TreeSet<>();
        Set<String> metricNames = new TreeSet<>();

        List<ComparisonResponse.RunSummary> summaries =
                new ArrayList<>();

        for (Run run : runs) {
            var summary = buildRunSummary(userId, run);

            parameterNames.addAll(
                    summary.parameters().keySet()
            );

            metricNames.addAll(
                    summary.metrics().keySet()
            );

            summaries.add(summary);
        }

        ComparisonResponse.Ranking ranking = null;

        if (rankingMetric != null) {
            ranking = calculateRanking(
                    summaries,
                    rankingMetric,
                    direction
            );
        }

        return new ComparisonResponse(
                List.copyOf(parameterNames),
                List.copyOf(metricNames),
                List.copyOf(summaries),
                ranking
        );
    }

    @Transactional(readOnly = true)
    public MetricHistoryResponse compareHistory(
            long userId,
            List<Long> runIds,
            String metric
    ) {
        validateRunIds(runIds);

        String normalizedMetric = normalizeMetricName(metric);

        List<Run> runs = resolveRuns(userId, runIds);

        List<MetricHistoryResponse.Series> series =
                new ArrayList<>();

        for (Run run : runs) {
            var points = metricApi.getMetricHistory(
                            userId,
                            run.id(),
                            normalizedMetric
                    )
                    .stream()
                    .map(value ->
                            new MetricHistoryResponse.MetricPoint(
                                    value.step(),
                                    value.value()
                            )
                    )
                    .toList();

            series.add(
                    new MetricHistoryResponse.Series(
                            run.id(),
                            run.name(),
                            points
                    )
            );
        }

        return new MetricHistoryResponse(
                normalizedMetric,
                List.copyOf(series)
        );
    }

    private ComparisonResponse.RunSummary buildRunSummary(
            long userId,
            Run run
    ) {
        Map<String, String> parameters = new TreeMap<>();

        parameterApi.getParameters(userId, run.id())
                .forEach(parameter ->
                        parameters.put(
                                parameter.name(),
                                parameter.value()
                        )
                );

        Map<String, ComparisonResponse.MetricValue> metrics =
                new TreeMap<>();

        metricApi.getLatestMetrics(userId, run.id())
                .forEach(metric ->
                        metrics.put(
                                metric.name(),
                                new ComparisonResponse.MetricValue(
                                        metric.value(),
                                        metric.step()
                                )
                        )
                );

        return new ComparisonResponse.RunSummary(
                run.id(),
                run.experimentId(),
                run.name(),
                run.status(),
                parameters,
                metrics
        );
    }

    private ComparisonResponse.Ranking calculateRanking(
            List<ComparisonResponse.RunSummary> runs,
            String metric,
            ComparisonDirection direction
    ) {
        Double bestValue = null;
        List<Long> bestRunIds = new ArrayList<>();

        for (var run : runs) {
            var metricValue = run.metrics().get(metric);

            if (metricValue == null) {
                continue;
            }

            double value = metricValue.value();

            boolean isBetter = bestValue == null
                    || isBetterValue(value, bestValue, direction);

            if (isBetter) {
                bestValue = value;

                bestRunIds.clear();
                bestRunIds.add(run.runId());

            } else if (value == bestValue) {
                bestRunIds.add(run.runId());
            }
        }

        return new ComparisonResponse.Ranking(
                metric,
                direction,
                bestValue,
                List.copyOf(bestRunIds)
        );
    }

    private boolean isBetterValue(
            double candidate,
            double current,
            ComparisonDirection direction
    ) {
        return switch (direction) {
            case MAXIMIZE -> candidate > current;
            case MINIMIZE -> candidate < current;
        };
    }

    private List<Run> resolveRuns(
            long userId,
            List<Long> runIds
    ) {
        return runIds.stream()
                .map(runId -> runApi.getRun(userId, runId))
                .toList();
    }

    private void validateRunIds(List<Long> runIds) {
        if (runIds == null
                || runIds.size() < MIN_RUNS
                || runIds.size() > MAX_RUNS) {

            throw new IllegalArgumentException(
                    "Between 2 and 20 runs must be selected"
            );
        }

        if (runIds.stream().anyMatch(
                id -> id == null || id <= 0
        )) {
            throw new IllegalArgumentException(
                    "Run IDs must be positive"
            );
        }

        if (new HashSet<>(runIds).size() != runIds.size()) {
            throw new IllegalArgumentException(
                    "Duplicate run IDs are not allowed"
            );
        }
    }

    private String normalizeMetricName(String name) {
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
}
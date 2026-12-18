package com.mltracker.app.comparison.dto;

import com.mltracker.app.comparison.ComparisonDirection;
import com.mltracker.app.run.RunStatus;

import java.util.List;
import java.util.Map;

public record ComparisonResponse(

        List<String> parameterNames,
        List<String> metricNames,
        List<RunSummary> runs,
        Ranking ranking

) {

    public record RunSummary(
            long runId,
            long experimentId,
            String name,
            RunStatus status,
            Map<String, String> parameters,
            Map<String, MetricValue> metrics
    ) {
    }

    public record MetricValue(
            double value,
            long step
    ) {
    }

    public record Ranking(
            String metric,
            ComparisonDirection direction,
            Double bestValue,
            List<Long> bestRunIds
    ) {
    }
}
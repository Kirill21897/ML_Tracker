package com.mltracker.app.comparison.dto;

import java.util.List;

public record MetricHistoryResponse(

        String metric,
        List<Series> series

) {

    public record Series(
            long runId,
            String runName,
            List<MetricPoint> points
    ) {
    }

    public record MetricPoint(
            long step,
            double value
    ) {
    }
}
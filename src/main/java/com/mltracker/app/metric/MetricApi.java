package com.mltracker.app.metric;

import java.util.List;

public interface MetricApi {

    List<Metric> getMetrics(long userId, long runId);

    List<Metric> getMetricHistory(
            long userId,
            long runId,
            String name
    );

    List<Metric> getLatestMetrics(long userId, long runId);
}
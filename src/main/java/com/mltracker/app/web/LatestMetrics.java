package com.mltracker.app.web;

import com.mltracker.app.metric.Metric;
import com.mltracker.app.metric.MetricApi;
import com.mltracker.app.run.Run;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Latest metric values of several runs and the "key metrics" shown in tables. */
@Component
public class LatestMetrics {

    private final MetricApi metricApi;

    public LatestMetrics(MetricApi metricApi) {
        this.metricApi = metricApi;
    }

    /** runId -> (metric name -> latest value). */
    public Map<Long, Map<String, Double>> load(long userId, List<Run> runs) {
        Map<Long, Map<String, Double>> result = new HashMap<>();

        for (Run run : runs) {
            Map<String, Double> values = new HashMap<>();
            for (Metric metric : metricApi.getLatestMetrics(userId, run.id())) {
                values.put(metric.name(), metric.value());
            }
            result.put(run.id(), values);
        }

        return result;
    }

    /** Names logged by the most runs, ties alphabetically; at most {@code limit}. */
    public static List<String> keyMetrics(Map<Long, Map<String, Double>> latest, int limit) {
        Map<String, Integer> frequency = new TreeMap<>();

        latest.values().forEach(values ->
            values.keySet().forEach(name -> frequency.merge(name, 1, Integer::sum))
        );

        return frequency.entrySet().stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()))
            .limit(limit)
            .map(Map.Entry::getKey)
            .toList();
    }

    /** Spec default: MINIMIZE for names containing "loss" or "error", otherwise MAXIMIZE. */
    public static boolean lowerIsBetter(String metric) {
        String name = metric.toLowerCase(Locale.ROOT);
        return name.contains("loss") || name.contains("error");
    }

    /** Comparator putting the best value first and missing values last. */
    public static Comparator<Double> bestFirst(String metric) {
        Comparator<Double> natural = Comparator.naturalOrder();
        return Comparator.nullsLast(lowerIsBetter(metric) ? natural : natural.reversed());
    }
}

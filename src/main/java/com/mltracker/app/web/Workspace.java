package com.mltracker.app.web;

import com.mltracker.app.experiment.Experiment;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunApi;
import com.mltracker.app.run.RunStatus;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Read-only snapshot of a user's experiments and runs, assembled from the
 * existing services. The backend has no aggregate endpoints, so the
 * view layer computes counters itself.
 */
@Component
public class Workspace {

    private final ExperimentService experimentService;
    private final RunApi runApi;

    public Workspace(
            ExperimentService experimentService,
            RunApi runApi) {

        this.experimentService = experimentService;
        this.runApi = runApi;
    }

    public Snapshot load(long userId) {

        Map<Experiment, List<Run>> runsByExperiment = new LinkedHashMap<>();

        for (Experiment experiment : experimentService.getAll(userId)) {
            runsByExperiment.put(
                experiment,
                runApi.getRuns(userId, experiment.id())
            );
        }

        return new Snapshot(runsByExperiment);
    }

    public record RunRow(Run run, Experiment experiment) {}

    public record ExperimentSummary(
        Experiment experiment,
        List<Run> runs,
        Instant lastActivity,
        Map<RunStatus, Long> statusCounts
    ) {
        public long runCount() {
            return runs.size();
        }

        public long count(RunStatus status) {
            return statusCounts.getOrDefault(status, 0L);
        }

        public long runningCount() {
            return count(RunStatus.RUNNING);
        }

        /** Proportional status bar: finished, running, failed, cancelled. */
        public List<Segment> segments() {
            List<Segment> segments = new ArrayList<>();
            long offset = 0;

            for (RunStatus status : List.of(
                    RunStatus.FINISHED,
                    RunStatus.RUNNING,
                    RunStatus.FAILED,
                    RunStatus.CANCELLED)) {

                long length = count(status);

                if (length > 0) {
                    segments.add(new Segment(
                        status.name().toLowerCase(java.util.Locale.ROOT),
                        offset,
                        length
                    ));
                    offset += length;
                }
            }

            return segments;
        }
    }

    public record Segment(String status, long offset, long length) {}

    public static final class Snapshot {

        private final Map<Experiment, List<Run>> runsByExperiment;

        Snapshot(Map<Experiment, List<Run>> runsByExperiment) {
            this.runsByExperiment = runsByExperiment;
        }

        public List<Experiment> experiments() {
            return List.copyOf(runsByExperiment.keySet());
        }

        public List<RunRow> runs() {
            List<RunRow> rows = new ArrayList<>();

            runsByExperiment.forEach((experiment, runs) ->
                runs.forEach(run -> rows.add(new RunRow(run, experiment)))
            );

            rows.sort(Comparator
                .comparing((RunRow row) -> row.run().startedAt())
                .thenComparingLong(row -> row.run().id())
                .reversed());

            return rows;
        }

        public Map<RunStatus, Long> statusCounts() {
            Map<RunStatus, Long> counts = new EnumMap<>(RunStatus.class);

            for (RunStatus status : RunStatus.values()) {
                counts.put(status, 0L);
            }

            runsByExperiment.values().forEach(runs ->
                runs.forEach(run -> counts.merge(run.status(), 1L, Long::sum))
            );

            return counts;
        }

        public List<ExperimentSummary> summaries() {
            List<ExperimentSummary> summaries = new ArrayList<>();

            runsByExperiment.forEach((experiment, runs) -> {
                Map<RunStatus, Long> counts = new EnumMap<>(RunStatus.class);
                Instant lastActivity = experiment.updatedAt();

                for (Run run : runs) {
                    counts.merge(run.status(), 1L, Long::sum);

                    lastActivity = latest(lastActivity, run.startedAt());
                    lastActivity = latest(lastActivity, run.endedAt());
                }

                summaries.add(new ExperimentSummary(
                    experiment, runs, lastActivity, counts
                ));
            });

            summaries.sort(Comparator
                .comparing(ExperimentSummary::lastActivity)
                .reversed());

            return summaries;
        }

        public Optional<Instant> lastActivity() {
            return summaries().stream()
                .map(ExperimentSummary::lastActivity)
                .findFirst();
        }

        public long runCount() {
            return runsByExperiment.values().stream()
                .mapToLong(List::size)
                .sum();
        }

        private static Instant latest(Instant a, Instant b) {
            if (b == null) {
                return a;
            }
            return a == null || b.isAfter(a) ? b : a;
        }
    }
}

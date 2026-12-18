package com.mltracker.app.web;

import com.mltracker.app.metric.Metric;
import com.mltracker.app.metric.MetricApi;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunStatus;
import com.mltracker.app.user.User;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

@Controller
public class OverviewController {

    private static final int RECENT_RUNS = 5;
    private static final int RECENT_EXPERIMENTS = 3;

    private final CurrentUser currentUser;
    private final Workspace workspace;
    private final MetricApi metricApi;
    private final Formats fmt;

    public OverviewController(
            CurrentUser currentUser,
            Workspace workspace,
            MetricApi metricApi,
            Formats fmt) {

        this.currentUser = currentUser;
        this.workspace = workspace;
        this.metricApi = metricApi;
        this.fmt = fmt;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/overview";
    }

    @GetMapping("/overview")
    public String overview(Authentication authentication, Model model) {

        User user = currentUser.require(authentication);
        Workspace.Snapshot snapshot = workspace.load(user.id());

        model.addAttribute("nav", "overview");
        model.addAttribute("crumbs", List.of(
            Crumb.link("Workspace", "/overview"),
            Crumb.current("Overview")
        ));

        if (snapshot.experiments().isEmpty()) {
            model.addAttribute("empty", true);
            return "overview";
        }

        Instant weekAgo = Instant.now().minus(Duration.ofDays(7));

        List<Workspace.RunRow> runs = snapshot.runs();
        Map<RunStatus, Long> statusCounts = snapshot.statusCounts();

        long total = runs.size();

        Optional<Instant> oldestRunning = runs.stream()
            .map(Workspace.RunRow::run)
            .filter(run -> run.status() == RunStatus.RUNNING)
            .map(Run::startedAt)
            .min(Comparator.naturalOrder());

        model.addAttribute("empty", false);
        model.addAttribute("experimentTotal", snapshot.experiments().size());
        model.addAttribute(
            "experimentsThisWeek",
            snapshot.experiments().stream()
                .filter(e -> e.createdAt().isAfter(weekAgo))
                .count()
        );
        model.addAttribute("runTotal", total);
        model.addAttribute(
            "runsThisWeek",
            runs.stream()
                .filter(row -> row.run().startedAt().isAfter(weekAgo))
                .count()
        );
        model.addAttribute("runningCount", statusCounts.get(RunStatus.RUNNING));
        model.addAttribute("longestRunningSince", oldestRunning.orElse(null));
        model.addAttribute("finishedCount", statusCounts.get(RunStatus.FINISHED));
        model.addAttribute(
            "finishedShare",
            fmt.percent(statusCounts.get(RunStatus.FINISHED), total)
        );
        model.addAttribute("statusCounts", statusCounts);
        model.addAttribute("legendStatuses", List.of(
            RunStatus.FINISHED,
            RunStatus.FAILED,
            RunStatus.CANCELLED,
            RunStatus.RUNNING
        ));
        model.addAttribute("statusAriaLabel", String.format(
            "Runs by status: %d finished, %d failed, %d cancelled, %d running",
            statusCounts.get(RunStatus.FINISHED),
            statusCounts.get(RunStatus.FAILED),
            statusCounts.get(RunStatus.CANCELLED),
            statusCounts.get(RunStatus.RUNNING)
        ));
        model.addAttribute("statusChart", Map.of(
            "finished", statusCounts.get(RunStatus.FINISHED),
            "failed", statusCounts.get(RunStatus.FAILED),
            "cancelled", statusCounts.get(RunStatus.CANCELLED),
            "running", statusCounts.get(RunStatus.RUNNING)
        ));

        List<Workspace.RunRow> recentRuns = runs.stream()
            .limit(RECENT_RUNS)
            .toList();

        addKeyMetric(user.id(), recentRuns, model);

        model.addAttribute("recentRuns", recentRuns);
        model.addAttribute(
            "recentExperiments",
            snapshot.summaries().stream().limit(RECENT_EXPERIMENTS).toList()
        );

        return "overview";
    }

    /**
     * The extra column of "Recent runs": the metric logged by most of the
     * shown runs (ties broken alphabetically). Omitted if none is logged.
     */
    private void addKeyMetric(
            long userId,
            List<Workspace.RunRow> rows,
            Model model) {

        Map<Long, Map<String, Double>> latest = new HashMap<>();
        Map<String, Integer> frequency = new TreeMap<>();

        for (Workspace.RunRow row : rows) {
            Map<String, Double> values = new HashMap<>();

            for (Metric metric : metricApi.getLatestMetrics(userId, row.run().id())) {
                values.put(metric.name(), metric.value());
                frequency.merge(metric.name(), 1, Integer::sum);
            }

            latest.put(row.run().id(), values);
        }

        String keyMetric = frequency.entrySet().stream()
            .max(Map.Entry.<String, Integer>comparingByValue()
                .thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder())))
            .map(Map.Entry::getKey)
            .orElse(null);

        Map<Long, Double> keyValues = new HashMap<>();

        if (keyMetric != null) {
            latest.forEach((runId, values) -> {
                if (values.containsKey(keyMetric)) {
                    keyValues.put(runId, values.get(keyMetric));
                }
            });
        }

        model.addAttribute("keyMetric", keyMetric);
        model.addAttribute("keyMetricValues", keyValues);
    }
}

package com.mltracker.app.web;

import com.mltracker.app.comparison.ComparisonDirection;
import com.mltracker.app.comparison.ComparisonService;
import com.mltracker.app.comparison.dto.ComparisonResponse;
import com.mltracker.app.comparison.dto.MetricHistoryResponse;
import com.mltracker.app.experiment.Experiment;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.run.Run;
import com.mltracker.app.user.User;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Compare · select (choose 2–20 runs, across experiments) and the comparison
 * dashboard. The selection, target metric and direction live in the URL.
 */
@Controller
public class ComparePagesController {

    static final int MIN_RUNS = 2;   // ComparisonService.MIN_RUNS
    static final int MAX_RUNS = 20;  // ComparisonService.MAX_RUNS

    private static final String[] POINT_STYLES = {"circle", "rect", "triangle", "diamond"};

    private final CurrentUser currentUser;
    private final Workspace workspace;
    private final LatestMetrics latestMetrics;
    private final ComparisonService comparisonService;
    private final ExperimentService experimentService;

    public ComparePagesController(
            CurrentUser currentUser,
            Workspace workspace,
            LatestMetrics latestMetrics,
            ComparisonService comparisonService,
            ExperimentService experimentService) {

        this.currentUser = currentUser;
        this.workspace = workspace;
        this.latestMetrics = latestMetrics;
        this.comparisonService = comparisonService;
        this.experimentService = experimentService;
    }

    // ------------------------------------------------------------------
    // Select
    // ------------------------------------------------------------------

    @GetMapping("/compare")
    public String select(
            Authentication authentication,
            @RequestParam(name = "experiment", required = false) Long experimentId,
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "runs", required = false) List<String> runsParam,
            Model model) {

        User user = currentUser.require(authentication);
        Workspace.Snapshot snapshot = workspace.load(user.id());

        Map<Long, Workspace.RunRow> byId = new LinkedHashMap<>();
        snapshot.runs().forEach(row -> byId.put(row.run().id(), row));

        List<Long> selectedIds = parseIds(runsParam).stream()
            .filter(byId::containsKey)
            .limit(MAX_RUNS)
            .toList();

        Map<Long, Map<String, Double>> latest = latestMetrics.load(
            user.id(), snapshot.runs().stream().map(Workspace.RunRow::run).toList());
        List<String> keys = LatestMetrics.keyMetrics(latest, 1);
        String keyMetric = keys.isEmpty() ? null : keys.getFirst();

        String query = q.strip();
        String needle = query.toLowerCase(Locale.ROOT).replace("#", "");
        Long experimentFilter = experimentId != null
            && snapshot.experiments().stream().anyMatch(e -> e.id() == experimentId) ? experimentId : null;

        List<Group> groups = new ArrayList<>();
        for (Workspace.ExperimentSummary summary : snapshot.summaries()) {
            Experiment experiment = summary.experiment();
            if (experimentFilter != null && experiment.id() != experimentFilter) continue;

            List<Run> runs = summary.runs().stream()
                .filter(r -> needle.isEmpty()
                    || r.name().toLowerCase(Locale.ROOT).contains(needle)
                    || Long.toString(r.id()).equals(needle))
                .sorted(Comparator.comparing(Run::startedAt).thenComparingLong(Run::id).reversed())
                .toList();

            if (!runs.isEmpty()) groups.add(new Group(experiment, runs));
        }

        Set<Long> visible = groups.stream()
            .flatMap(g -> g.runs().stream()).map(Run::id).collect(Collectors.toSet());

        List<Selected> selected = new ArrayList<>();
        for (int i = 0; i < selectedIds.size(); i++) {
            Workspace.RunRow row = byId.get(selectedIds.get(i));
            selected.add(new Selected(row.run(), row.experiment(), Series.of(i)));
        }

        model.addAttribute("nav", "compare");
        model.addAttribute("crumbs", List.of(Crumb.current("Compare")));
        model.addAttribute("experiments", snapshot.summaries().stream()
            .map(Workspace.ExperimentSummary::experiment).toList());
        model.addAttribute("experimentFilter", experimentFilter);
        model.addAttribute("q", query);
        model.addAttribute("groups", groups);
        model.addAttribute("totalRuns", byId.size());
        model.addAttribute("latest", latest);
        model.addAttribute("keyMetric", keyMetric);
        model.addAttribute("selected", selected);
        model.addAttribute("selectedData", selected.stream()
            .map(s -> Map.of("id", s.run().id(), "name", s.run().name(), "experiment", s.experiment().name()))
            .toList());
        model.addAttribute("selectedIds", selectedIds);
        model.addAttribute("selectedJoined", join(selectedIds));
        model.addAttribute("hiddenSelected", selectedIds.stream().filter(id -> !visible.contains(id)).toList());
        model.addAttribute("minRuns", MIN_RUNS);
        model.addAttribute("maxRuns", MAX_RUNS);

        return "compare/select";
    }

    // ------------------------------------------------------------------
    // Dashboard
    // ------------------------------------------------------------------

    @GetMapping("/compare/view")
    public String view(
            Authentication authentication,
            @RequestParam(name = "runs", required = false) List<String> runsParam,
            @RequestParam(name = "metric", required = false) String metricParam,
            @RequestParam(name = "dir", required = false) String dirParam,
            @RequestParam(name = "dirFor", required = false) String dirFor,
            @RequestParam(name = "diff", required = false) String diff,
            Model model) {

        User user = currentUser.require(authentication);
        List<Long> ids = parseIds(runsParam);

        model.addAttribute("nav", "compare");

        if (ids.size() < MIN_RUNS) {
            model.addAttribute("crumbs", List.of(Crumb.link("Compare", "/compare"), Crumb.current("Select runs")));
            model.addAttribute("selectedJoined", join(ids));
            model.addAttribute("selectedCount", ids.size());
            return "compare/minimum";
        }

        if (ids.size() > MAX_RUNS) {
            ids = ids.subList(0, MAX_RUNS);
            model.addAttribute("toast", "Showing the first " + MAX_RUNS + " runs");
        }

        // Throws RunNotFoundException (→ 404) for someone else's run.
        ComparisonResponse comparison = comparisonService.compareRuns(user.id(), ids, null, null);

        Map<Long, Experiment> experiments = new HashMap<>();
        for (ComparisonResponse.RunSummary run : comparison.runs()) {
            experiments.computeIfAbsent(run.experimentId(),
                id -> experimentService.getExperiment(user.id(), id));
        }

        List<Column> columns = new ArrayList<>();
        for (int i = 0; i < comparison.runs().size(); i++) {
            ComparisonResponse.RunSummary run = comparison.runs().get(i);
            columns.add(new Column(run, experiments.get(run.experimentId()), Series.of(i)));
        }

        // Target metric: requested one if any run logged it, else the most common.
        List<String> metricNames = comparison.metricNames();
        String metric = metricParam != null && metricNames.contains(metricParam) ? metricParam : defaultMetric(comparison);

        boolean lowerIsBetter = metric != null && metric.equals(dirFor) && dirParam != null
            ? "min".equalsIgnoreCase(dirParam)
            : metric != null && LatestMetrics.lowerIsBetter(metric);
        ComparisonDirection direction = lowerIsBetter ? ComparisonDirection.MINIMIZE : ComparisonDirection.MAXIMIZE;

        List<RankRow> ranking = metric == null ? List.of() : rank(columns, metric, lowerIsBetter);
        List<RankRow> best = ranking.stream().filter(RankRow::best).toList();
        Double nextValue = ranking.stream()
            .filter(r -> r.value() != null && !r.best())
            .map(RankRow::value).findFirst().orElse(null);
        Double gap = best.isEmpty() || nextValue == null ? null : best.getFirst().value() - nextValue;

        Map<String, Object> history = new LinkedHashMap<>();
        Map<Long, Integer> steps = new HashMap<>();
        if (metric != null) {
            MetricHistoryResponse response = comparisonService.compareHistory(user.id(), ids, metric);
            for (MetricHistoryResponse.Series s : response.series()) {
                steps.put(s.runId(), s.points().size());
                history.put(Long.toString(s.runId()), s.points().stream()
                    .map(p -> List.of(p.step(), p.value())).toList());
            }
        }

        // Metric and parameter tables
        List<MetricRow> metricRows = metricNames.stream()
            .map(name -> metricRow(name, columns,
                name.equals(metric) ? lowerIsBetter : LatestMetrics.lowerIsBetter(name)))
            .toList();

        boolean onlyDiff = diff != null;
        List<ParamRow> paramRows = comparison.parameterNames().stream()
            .map(name -> {
                List<String> values = columns.stream().map(c -> c.run().parameters().get(name)).toList();
                boolean differs = new LinkedHashSet<>(values).size() > 1;
                return new ParamRow(name, values, differs);
            })
            .filter(r -> !onlyDiff || r.differs())
            .toList();

        // Chart payload for compare.js
        List<Map<String, Object>> chartRuns = new ArrayList<>();
        for (Column c : columns) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", c.run().runId());
            entry.put("name", c.run().name());
            entry.put("index", c.series().index());
            ComparisonResponse.MetricValue v = metric == null ? null : c.run().metrics().get(metric);
            entry.put("value", v == null ? null : v.value());
            entry.put("points", history.getOrDefault(Long.toString(c.run().runId()), List.of()));
            chartRuns.add(entry);
        }
        Map<String, Object> chart = new LinkedHashMap<>();
        chart.put("metric", metric);
        chart.put("lowerIsBetter", lowerIsBetter);
        chart.put("runs", chartRuns);

        String runsJoined = join(columns.stream().map(c -> c.run().runId()).toList());
        long experimentCount = columns.stream().map(c -> c.run().experimentId()).distinct().count();

        model.addAttribute("crumbs", List.of(
            Crumb.link("Compare", "/compare?runs=" + runsJoined),
            Crumb.current(columns.size() + " runs")));
        model.addAttribute("columns", columns);
        model.addAttribute("subtitle", columns.size() + " runs from "
            + experimentCount + (experimentCount == 1 ? " experiment" : " experiments"));
        model.addAttribute("runsJoined", runsJoined);
        model.addAttribute("metric", metric);
        model.addAttribute("metricNames", metricNames);
        model.addAttribute("lowerIsBetter", lowerIsBetter);
        model.addAttribute("direction", direction.name());
        model.addAttribute("ranking", ranking);
        model.addAttribute("best", best);
        model.addAttribute("bestSteps", steps);
        model.addAttribute("gap", gap);
        model.addAttribute("metricRows", metricRows);
        model.addAttribute("paramRows", paramRows);
        model.addAttribute("paramTotal", comparison.parameterNames().size());
        model.addAttribute("onlyDiff", onlyDiff);
        model.addAttribute("chart", chart);
        model.addAttribute("removeUrls", columns.stream().collect(Collectors.toMap(
            c -> c.run().runId(),
            c -> viewUrl(columns.stream().map(x -> x.run().runId())
                .filter(id -> id != c.run().runId()).toList(), metric, dirParam, dirFor))));

        return "compare/view";
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** Ranking by latest value; equal values share a place (1, 1, 3); N/A last. */
    static List<RankRow> rank(List<Column> columns, String metric, boolean lowerIsBetter) {
        Comparator<Double> order = lowerIsBetter ? Comparator.naturalOrder() : Comparator.reverseOrder();

        List<RankRow> withValue = new ArrayList<>();
        List<RankRow> missing = new ArrayList<>();
        for (Column c : columns) {
            ComparisonResponse.MetricValue v = c.run().metrics().get(metric);
            if (v == null) missing.add(new RankRow(c, null, null, false));
            else withValue.add(new RankRow(c, v.value(), null, false));
        }
        withValue.sort(Comparator.comparing(RankRow::value, order));

        List<RankRow> ranked = new ArrayList<>();
        Double bestValue = withValue.isEmpty() ? null : withValue.getFirst().value();
        for (RankRow row : withValue) {
            int place = 1 + (int) withValue.stream()
                .filter(o -> order.compare(o.value(), row.value()) < 0).count();
            ranked.add(new RankRow(row.column(), row.value(), place, row.value().equals(bestValue)));
        }
        ranked.addAll(missing);
        return ranked;
    }

    private static MetricRow metricRow(String name, List<Column> columns, boolean lowerIsBetter) {
        List<Double> values = columns.stream()
            .map(c -> c.run().metrics().get(name))
            .map(v -> v == null ? null : v.value())
            .toList();
        Double best = values.stream().filter(Objects::nonNull)
            .min(lowerIsBetter ? Comparator.naturalOrder() : Comparator.<Double>reverseOrder())
            .orElse(null);
        List<Boolean> isBest = values.stream().map(v -> v != null && v.equals(best)).toList();
        return new MetricRow(name, lowerIsBetter, values, isBest);
    }

    private static String defaultMetric(ComparisonResponse comparison) {
        Map<Long, Map<String, Double>> latest = new HashMap<>();
        for (ComparisonResponse.RunSummary run : comparison.runs()) {
            Map<String, Double> values = new HashMap<>();
            run.metrics().forEach((k, v) -> values.put(k, v.value()));
            latest.put(run.runId(), values);
        }
        List<String> keys = LatestMetrics.keyMetrics(latest, 1);
        return keys.isEmpty() ? null : keys.getFirst();
    }

    /** "1,2,3" and repeated runs=1&runs=2 alike; invalid and duplicate IDs are dropped. */
    static List<Long> parseIds(List<String> raw) {
        Set<Long> ids = new LinkedHashSet<>();
        if (raw == null) return List.of();
        for (String part : raw) {
            for (String token : part.split(",")) {
                try {
                    long id = Long.parseLong(token.strip().replace("#", ""));
                    if (id > 0) ids.add(id);
                } catch (NumberFormatException ignored) {
                    // skip
                }
            }
        }
        return List.copyOf(ids);
    }

    private static String join(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static String viewUrl(List<Long> ids, String metric, String dir, String dirFor) {
        UriComponentsBuilder b = UriComponentsBuilder.fromPath("/compare/view").queryParam("runs", join(ids));
        if (metric != null) b.queryParam("metric", metric);
        if (dir != null && dirFor != null) b.queryParam("dir", dir).queryParam("dirFor", dirFor);
        return b.build().encode().toUriString();
    }

    /** Series style by selection order, same rule as charts.js seriesStyle(). */
    public record Series(int index, int color, String point, int dash) {
        static Series of(int index) {
            return new Series(index, index % 8 + 1, POINT_STYLES[index % 4], (index + index / 8) % 4);
        }
    }

    public record Group(Experiment experiment, List<Run> runs) {}

    public record Selected(Run run, Experiment experiment, Series series) {}

    public record Column(ComparisonResponse.RunSummary run, Experiment experiment, Series series) {}

    public record RankRow(Column column, Double value, Integer place, boolean best) {}

    public record MetricRow(String name, boolean lowerIsBetter, List<Double> values, List<Boolean> best) {}

    public record ParamRow(String name, List<String> values, boolean differs) {}
}

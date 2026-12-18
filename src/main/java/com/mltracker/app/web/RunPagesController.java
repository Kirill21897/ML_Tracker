package com.mltracker.app.web;

import com.mltracker.app.artifact.Artifact;
import com.mltracker.app.artifact.ArtifactApi;
import com.mltracker.app.experiment.Experiment;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.metric.Metric;
import com.mltracker.app.metric.MetricConflictException;
import com.mltracker.app.metric.MetricService;
import com.mltracker.app.parameter.Parameter;
import com.mltracker.app.parameter.ParameterConflictException;
import com.mltracker.app.parameter.ParameterService;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunService;
import com.mltracker.app.run.RunStatus;
import com.mltracker.app.run.RunStatusConflictException;
import com.mltracker.app.user.User;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Create run (dialog on the experiment page) and the four Run Details tabs.
 * Status changes, parameters and metrics are plain form posts (PRG);
 * artifacts are uploaded by JS straight to the REST API for progress.
 */
@Controller
public class RunPagesController {

    static final int NAME_MAX = 128;          // CreateRunRequest, LogParameterRequest, LogMetricRequest
    static final int PARAM_VALUE_MAX = 4096;  // LogParameterRequest
    static final long UPLOAD_MAX_BYTES = 100L * 1024 * 1024; // ArtifactService.MAX_FILE_SIZE

    static final String FINISHED_MESSAGE = "This run is already finished — it can’t be changed.";

    private static final Pattern FAMILY_PREFIX =
        Pattern.compile("^(train|training|val|valid|validation|test|eval)[_./-]");

    private final CurrentUser currentUser;
    private final ExperimentService experimentService;
    private final RunService runService;
    private final ParameterService parameterService;
    private final MetricService metricService;
    private final ArtifactApi artifactApi;
    private final Formats fmt;

    public RunPagesController(
            CurrentUser currentUser,
            ExperimentService experimentService,
            RunService runService,
            ParameterService parameterService,
            MetricService metricService,
            ArtifactApi artifactApi,
            Formats fmt) {

        this.currentUser = currentUser;
        this.experimentService = experimentService;
        this.runService = runService;
        this.parameterService = parameterService;
        this.metricService = metricService;
        this.artifactApi = artifactApi;
        this.fmt = fmt;
    }

    /** Finish / Cancel dialog opened by the server (no-JS link ?confirm=finish|cancel). */
    @ModelAttribute("confirm")
    public String confirm(@RequestParam(name = "confirm", required = false) String confirm) {
        return confirm;
    }

    @ModelAttribute("confirmKinds")
    public List<String> confirmKinds() {
        return List.of("finish", "cancel");
    }

    // ------------------------------------------------------------------
    // Create run
    // ------------------------------------------------------------------

    @GetMapping("/experiments/{id}/runs/new")
    public String newRun(Authentication authentication, @PathVariable("id") long id) {
        User user = currentUser.require(authentication);
        experimentService.getExperiment(user.id(), id);
        return "redirect:/experiments/" + id + "?newRun=1";
    }

    @PostMapping("/experiments/{id}/runs/new")
    public String createRun(
            Authentication authentication,
            @PathVariable("id") long id,
            @RequestParam(name = "name", defaultValue = "") String name,
            RedirectAttributes redirect) {

        User user = currentUser.require(authentication);
        experimentService.getExperiment(user.id(), id);

        String stripped = name.strip();
        String error = stripped.isEmpty() ? "Enter a run name"
            : stripped.length() > NAME_MAX ? "Keep it under " + NAME_MAX + " characters"
            : null;

        if (error == null) {
            try {
                Run run = runService.createRun(user.id(), id, stripped);
                redirect.addFlashAttribute("toast", "Run started");
                return "redirect:/runs/" + run.id();
            } catch (IllegalArgumentException exception) {
                error = "Something went wrong. Your changes weren’t saved.";
            }
        }

        redirect.addFlashAttribute("runName", name);
        redirect.addFlashAttribute("runError", error);
        return "redirect:/experiments/" + id + "?newRun=1";
    }

    // ------------------------------------------------------------------
    // Tabs
    // ------------------------------------------------------------------

    @GetMapping("/runs/{id}")
    public String overview(Authentication authentication, @PathVariable("id") long id, Model model) {
        RunView view = load(authentication, id, model, "overview");

        List<MetricSummary> cards = view.summaries().stream().limit(4).toList();
        List<Parameter> params = view.parameters().stream()
            .sorted(Comparator.comparing(Parameter::createdAt).thenComparing(Parameter::name))
            .limit(6)
            .toList();
        List<Artifact> recent = view.artifacts().stream()
            .sorted(Comparator.comparing(Artifact::createdAt).reversed())
            .limit(3)
            .toList();

        String primary = cards.isEmpty() ? null : cards.getFirst().name();

        model.addAttribute("cards", cards);
        model.addAttribute("primaryMetric", primary);
        model.addAttribute("chartData", chartData(view, primary == null ? List.of() : List.of(primary)));
        model.addAttribute("keyParameters", params);
        model.addAttribute("recentArtifacts", recent);
        model.addAttribute("lastStep", view.summaries().stream()
            .mapToLong(MetricSummary::step).max().orElse(-1));

        return "runs/overview";
    }

    @GetMapping("/runs/{id}/parameters")
    public String parameters(
            Authentication authentication,
            @PathVariable("id") long id,
            @RequestParam(name = "q", defaultValue = "") String q,
            Model model) {

        RunView view = load(authentication, id, model, "parameters");
        String needle = q.strip().toLowerCase(Locale.ROOT);

        model.addAttribute("q", q.strip());
        model.addAttribute("parameters", view.parameters().stream()
            .filter(p -> needle.isEmpty()
                || p.name().toLowerCase(Locale.ROOT).contains(needle)
                || p.value().toLowerCase(Locale.ROOT).contains(needle))
            .sorted(Comparator.comparing(Parameter::name, String.CASE_INSENSITIVE_ORDER))
            .toList());
        model.addAttribute("nameMax", NAME_MAX);
        model.addAttribute("valueMax", PARAM_VALUE_MAX);
        flashErrors(model);

        return "runs/parameters";
    }

    @GetMapping("/runs/{id}/metrics")
    public String metrics(
            Authentication authentication,
            @PathVariable("id") long id,
            @RequestParam(name = "metric", required = false) String metric,
            @RequestParam(name = "log", required = false) String openLog,
            Model model) {

        RunView view = load(authentication, id, model, "metrics");
        List<MetricSummary> summaries = view.summaries();

        String selected = summaries.stream().map(MetricSummary::name)
            .filter(n -> n.equals(metric)).findFirst()
            .orElse(summaries.isEmpty() ? null : summaries.getFirst().name());

        List<String> mainSeries = new ArrayList<>();
        List<String> sideSeries = new ArrayList<>();
        String mainTitle = null;
        String sideTitle = null;

        if (selected != null) {
            String family = family(selected);
            mainSeries.add(selected);
            summaries.stream().map(MetricSummary::name)
                .filter(n -> !n.equals(selected) && family(n).equals(family))
                .forEach(mainSeries::add);
            mainTitle = family + " by step";

            String sideFamily = summaries.stream().map(MetricSummary::name)
                .map(RunPagesController::family)
                .filter(f -> !f.equals(family))
                .filter(f -> f.contains("loss"))
                .findFirst()
                .orElse(null);
            if (sideFamily != null) {
                summaries.stream().map(MetricSummary::name)
                    .filter(n -> family(n).equals(sideFamily))
                    .forEach(sideSeries::add);
                sideTitle = sideFamily;
            }
        }

        List<String> charted = new ArrayList<>(mainSeries);
        charted.addAll(sideSeries);

        model.addAttribute("selectedMetric", selected);
        model.addAttribute("selectedLowerIsBetter", selected != null && LatestMetrics.lowerIsBetter(selected));
        model.addAttribute("mainSeries", mainSeries);
        model.addAttribute("sideSeries", sideSeries);
        model.addAttribute("mainTitle", mainTitle);
        model.addAttribute("sideTitle", sideTitle);
        model.addAttribute("chartData", chartData(view, charted));
        model.addAttribute("nameMax", NAME_MAX);
        model.addAttribute("logOpen", openLog != null || model.containsAttribute("formErrors"));
        flashErrors(model);

        return "runs/metrics";
    }

    @GetMapping("/runs/{id}/artifacts")
    public String artifacts(Authentication authentication, @PathVariable("id") long id, Model model) {
        RunView view = load(authentication, id, model, "artifacts");

        List<ArtifactRow> rows = view.artifacts().stream()
            .sorted(Comparator.comparing(Artifact::createdAt).reversed())
            .map(a -> new ArtifactRow(a, FileTypes.of(a.fileName())))
            .toList();

        model.addAttribute("artifactRows", rows);
        model.addAttribute("totalSize", fmt.fileSize(
            view.artifacts().stream().mapToLong(Artifact::sizeBytes).sum()));
        model.addAttribute("uploadMaxBytes", UPLOAD_MAX_BYTES);
        model.addAttribute("uploadMaxLabel", "100 MB");

        return "runs/artifacts";
    }

    // ------------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------------

    @PostMapping("/runs/{id}/status")
    public String updateStatus(
            Authentication authentication,
            @PathVariable("id") long id,
            @RequestParam(name = "status") String status,
            @RequestParam(name = "tab", defaultValue = "") String tab,
            RedirectAttributes redirect) {

        User user = currentUser.require(authentication);
        runService.getRun(user.id(), id);

        RunStatus target = switch (status.toLowerCase(Locale.ROOT)) {
            case "finished" -> RunStatus.FINISHED;
            case "cancelled" -> RunStatus.CANCELLED;
            default -> null;
        };

        if (target == null) {
            redirect.addFlashAttribute("toast", "Something went wrong. Your changes weren’t saved.");
            redirect.addFlashAttribute("toastType", "error");
        } else {
            try {
                runService.updateStatus(user.id(), id, target);
                redirect.addFlashAttribute("toast",
                    target == RunStatus.FINISHED ? "Run finished" : "Run cancelled");
            } catch (RunStatusConflictException exception) {
                redirect.addFlashAttribute("toast", FINISHED_MESSAGE);
                redirect.addFlashAttribute("toastType", "error");
            }
        }

        return "redirect:" + tabUrl(id, tab);
    }

    @PostMapping("/runs/{id}/parameters")
    public String addParameter(
            Authentication authentication,
            @PathVariable("id") long id,
            @RequestParam(name = "name", defaultValue = "") String name,
            @RequestParam(name = "value", defaultValue = "") String value,
            RedirectAttributes redirect) {

        User user = currentUser.require(authentication);
        Run run = runService.getRun(user.id(), id);

        Map<String, String> errors = new LinkedHashMap<>();
        String stripped = name.strip();

        if (stripped.isEmpty()) {
            errors.put("name", "Enter a parameter name");
        } else if (stripped.length() > NAME_MAX) {
            errors.put("name", "Keep it under " + NAME_MAX + " characters");
        } else if (parameterService.getParameters(user.id(), id).stream()
                .anyMatch(p -> p.name().equals(stripped))) {
            errors.put("name", "This parameter is already set and can’t be changed");
        }

        if (value.length() > PARAM_VALUE_MAX) {
            errors.put("value", "Keep it under " + PARAM_VALUE_MAX + " characters");
        }

        if (errors.isEmpty() && run.status().isTerminal()) {
            return finished(redirect, id, "parameters");
        }

        if (errors.isEmpty()) {
            try {
                parameterService.logParameter(user.id(), id, stripped, value);
                redirect.addFlashAttribute("toast", "Parameter added");
                return "redirect:/runs/" + id + "/parameters";
            } catch (ParameterConflictException exception) {
                if (runService.getRun(user.id(), id).status().isTerminal()) {
                    return finished(redirect, id, "parameters");
                }
                errors.put("name", "This parameter is already set and can’t be changed");
            } catch (IllegalArgumentException exception) {
                errors.put("form", "Something went wrong. Your changes weren’t saved.");
            }
        }

        redirect.addFlashAttribute("formValues", Map.of("name", name, "value", value));
        redirect.addFlashAttribute("formErrors", errors);
        return "redirect:/runs/" + id + "/parameters";
    }

    @PostMapping("/runs/{id}/metrics")
    public String logMetric(
            Authentication authentication,
            @PathVariable("id") long id,
            @RequestParam(name = "name", defaultValue = "") String name,
            @RequestParam(name = "value", defaultValue = "") String value,
            @RequestParam(name = "step", defaultValue = "") String step,
            RedirectAttributes redirect) {

        User user = currentUser.require(authentication);
        Run run = runService.getRun(user.id(), id);

        Map<String, String> errors = new LinkedHashMap<>();
        String stripped = name.strip();

        if (stripped.isEmpty()) {
            errors.put("name", "Enter a metric name");
        } else if (stripped.length() > NAME_MAX) {
            errors.put("name", "Keep it under " + NAME_MAX + " characters");
        }

        Double parsedValue = null;
        try {
            parsedValue = Double.valueOf(value.strip());
            if (!Double.isFinite(parsedValue)) parsedValue = null;
        } catch (NumberFormatException ignored) {
            // reported below
        }
        if (parsedValue == null) {
            errors.put("value", "Enter a number");
        }

        Long parsedStep = null;
        if (!step.isBlank()) {
            try {
                parsedStep = Long.valueOf(step.strip());
                if (parsedStep < 0) parsedStep = null;
            } catch (NumberFormatException ignored) {
                // reported below
            }
            if (parsedStep == null) {
                errors.put("step", "Step must be a whole number");
            }
        }

        if (errors.isEmpty() && run.status().isTerminal()) {
            return finished(redirect, id, "metrics");
        }

        if (errors.isEmpty()) {
            List<Metric> history = metricService.getMetricHistory(user.id(), id, stripped);
            long resolvedStep = parsedStep != null ? parsedStep
                : history.stream().mapToLong(Metric::step).max().orElse(-1) + 1;
            boolean stepTaken = history.stream().anyMatch(m -> m.step() == resolvedStep);

            if (stepTaken) {
                errors.put("step", "A value for step " + resolvedStep + " is already logged");
            } else {
                try {
                    metricService.logMetric(user.id(), id, stripped, parsedValue, resolvedStep);
                    redirect.addFlashAttribute("toast", "Metric logged");
                    return "redirect:/runs/" + id + "/metrics?metric=" + encode(stripped);
                } catch (MetricConflictException exception) {
                    if (runService.getRun(user.id(), id).status().isTerminal()) {
                        return finished(redirect, id, "metrics");
                    }
                    errors.put("step", "A value for step " + resolvedStep + " is already logged");
                } catch (IllegalArgumentException exception) {
                    errors.put("form", "Something went wrong. Your changes weren’t saved.");
                }
            }
        }

        redirect.addFlashAttribute("formValues", Map.of("name", name, "value", value, "step", step));
        redirect.addFlashAttribute("formErrors", errors);
        return "redirect:/runs/" + id + "/metrics?log=1";
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private RunView load(Authentication authentication, long runId, Model model, String tab) {
        User user = currentUser.require(authentication);
        Run run = runService.getRun(user.id(), runId);
        Experiment experiment = experimentService.getExperiment(user.id(), run.experimentId());

        List<Parameter> parameters = parameterService.getParameters(user.id(), runId);
        List<Metric> metrics = metricService.getMetrics(user.id(), runId);
        List<Artifact> artifacts = artifactApi.getArtifacts(user.id(), runId);

        Map<String, List<Metric>> history = new LinkedHashMap<>();
        metrics.stream()
            .sorted(Comparator.comparing(Metric::name).thenComparingLong(Metric::step))
            .forEach(m -> history.computeIfAbsent(m.name(), k -> new ArrayList<>()).add(m));

        List<MetricSummary> summaries = history.entrySet().stream()
            .map(e -> summarize(e.getKey(), e.getValue()))
            .sorted(Comparator.comparingInt((MetricSummary s) -> metricRank(s.name()))
                .thenComparing(MetricSummary::name))
            .toList();

        RunView view = new RunView(run, experiment, parameters, history, summaries, artifacts);

        model.addAttribute("nav", "experiments");
        model.addAttribute("crumbs", List.of(
            Crumb.link("Experiments", "/experiments"),
            Crumb.link(experiment.name(), "/experiments/" + experiment.id()),
            Crumb.current(run.name())
        ));
        model.addAttribute("run", run);
        model.addAttribute("experiment", experiment);
        model.addAttribute("tab", tab);
        model.addAttribute("running", run.status() == RunStatus.RUNNING);
        model.addAttribute("parameterCount", parameters.size());
        model.addAttribute("metricCount", summaries.size());
        model.addAttribute("artifactCount", artifacts.size());
        model.addAttribute("summaries", summaries);
        model.addAttribute("allParameters", parameters);
        return view;
    }

    private static MetricSummary summarize(String name, List<Metric> points) {
        boolean lower = LatestMetrics.lowerIsBetter(name);
        Metric latest = points.getLast();
        Metric best = points.getFirst();
        for (Metric m : points) {
            if (lower ? m.value() < best.value() : m.value() > best.value()) best = m;
        }
        return new MetricSummary(
            name, latest.value(), latest.step(), latest.createdAt(),
            best.value(), best.step(), points.size(), lower,
            points.size() > 1 && best.value() != latest.value()
        );
    }

    /** val_* first (what people usually watch), then everything else. */
    private static int metricRank(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith("val")) return 0;
        if (lower.startsWith("train")) return 2;
        return 1;
    }

    static String family(String metric) {
        return FAMILY_PREFIX.matcher(metric.toLowerCase(Locale.ROOT)).replaceFirst("");
    }

    /** {name: {lowerIsBetter, points: [[step, value], ...]}} for charts.js. */
    private static Map<String, Object> chartData(RunView view, List<String> names) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (String name : names) {
            List<Metric> points = view.history().getOrDefault(name, List.of());
            data.put(name, Map.of(
                "lowerIsBetter", LatestMetrics.lowerIsBetter(name),
                "points", points.stream().map(m -> List.of(m.step(), m.value())).toList()
            ));
        }
        return data;
    }

    private static void flashErrors(Model model) {
        Object errors = model.asMap().get("formErrors");
        Object values = model.asMap().get("formValues");
        model.addAttribute("errors", errors instanceof Map<?, ?> ? errors : Map.of());
        model.addAttribute("values", values instanceof Map<?, ?> ? values : Map.of());
    }

    private static String finished(RedirectAttributes redirect, long id, String tab) {
        redirect.addFlashAttribute("toast", FINISHED_MESSAGE);
        redirect.addFlashAttribute("toastType", "error");
        return "redirect:" + tabUrl(id, tab);
    }

    private static String tabUrl(long id, String tab) {
        return switch (Objects.requireNonNullElse(tab, "")) {
            case "parameters", "metrics", "artifacts" -> "/runs/" + id + "/" + tab;
            default -> "/runs/" + id;
        };
    }

    private static String encode(String value) {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    record RunView(
        Run run,
        Experiment experiment,
        List<Parameter> parameters,
        Map<String, List<Metric>> history,
        List<MetricSummary> summaries,
        List<Artifact> artifacts) {}

    public record MetricSummary(
        String name,
        double value,
        long step,
        java.time.Instant loggedAt,
        double best,
        long bestStep,
        int points,
        boolean lowerIsBetter,
        boolean showBest) {}

    public record ArtifactRow(Artifact artifact, FileTypes.FileType type) {}
}

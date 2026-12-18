package com.mltracker.app.web;

import com.mltracker.app.artifact.Artifact;
import com.mltracker.app.artifact.ArtifactApi;
import com.mltracker.app.artifact.storage.ArtifactStorage;
import com.mltracker.app.experiment.Experiment;
import com.mltracker.app.experiment.ExperimentNameConflictException;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunApi;
import com.mltracker.app.run.RunStatus;
import com.mltracker.app.user.User;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Experiments list, experiment details and the create / edit / delete dialogs.
 * Forms use POST-redirect-GET; validation errors come back as flash attributes
 * and re-open the dialog they belong to.
 */
@Controller
public class ExperimentPagesController {

    private static final Logger log =
        LoggerFactory.getLogger(ExperimentPagesController.class);

    static final int PAGE_SIZE = 20;
    static final int NAME_MAX = 128;          // ExperimentRequest / ExperimentService
    static final int DESCRIPTION_MAX = 2000;  // ExperimentRequest / ExperimentService

    private final CurrentUser currentUser;
    private final Workspace workspace;
    private final ExperimentService experimentService;
    private final RunApi runApi;
    private final ArtifactApi artifactApi;
    private final ArtifactStorage artifactStorage;
    private final LatestMetrics latestMetrics;
    private final Formats fmt;

    public ExperimentPagesController(
            CurrentUser currentUser,
            Workspace workspace,
            ExperimentService experimentService,
            RunApi runApi,
            ArtifactApi artifactApi,
            ArtifactStorage artifactStorage,
            LatestMetrics latestMetrics,
            Formats fmt) {

        this.currentUser = currentUser;
        this.workspace = workspace;
        this.experimentService = experimentService;
        this.runApi = runApi;
        this.artifactApi = artifactApi;
        this.artifactStorage = artifactStorage;
        this.latestMetrics = latestMetrics;
        this.fmt = fmt;
    }

    // ------------------------------------------------------------------
    // List
    // ------------------------------------------------------------------

    @GetMapping("/experiments")
    public String list(
            Authentication authentication,
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "sort", defaultValue = "updated") String sort,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "new", required = false) String openNew,
            @RequestParam(name = "edit", required = false) Long editId,
            @RequestParam(name = "delete", required = false) Long deleteId,
            Model model) {

        User user = currentUser.require(authentication);
        Workspace.Snapshot snapshot = workspace.load(user.id());

        String query = q.strip();
        String needle = query.toLowerCase(Locale.ROOT);

        List<Workspace.ExperimentSummary> rows = new ArrayList<>(
            snapshot.summaries().stream()
                .filter(s -> needle.isEmpty()
                    || s.experiment().name().toLowerCase(Locale.ROOT).contains(needle)
                    || s.experiment().description().toLowerCase(Locale.ROOT).contains(needle))
                .toList()
        );

        rows.sort(switch (sort) {
            case "name" -> Comparator.comparing(
                (Workspace.ExperimentSummary s) -> s.experiment().name(),
                String.CASE_INSENSITIVE_ORDER);
            case "created" -> Comparator.comparing(
                (Workspace.ExperimentSummary s) -> s.experiment().createdAt()).reversed();
            case "runs" -> Comparator.comparingLong(
                Workspace.ExperimentSummary::runCount).reversed();
            default -> Comparator.comparing(
                Workspace.ExperimentSummary::lastActivity).reversed();
        });

        Page<Workspace.ExperimentSummary> pageData = Page.of(rows, page, PAGE_SIZE);

        Map<Long, DeleteStats> deleteStats = new LinkedHashMap<>();
        for (Workspace.ExperimentSummary row : pageData.items()) {
            deleteStats.put(row.experiment().id(), deleteStats(user.id(), row.experiment(), row.runs()));
        }

        model.addAttribute("nav", "experiments");
        model.addAttribute("crumbs", List.of(
            Crumb.link("Workspace", "/overview"),
            Crumb.current("Experiments")
        ));
        model.addAttribute("q", query);
        model.addAttribute("sort", sort);
        model.addAttribute("sortOptions", List.of(
            new Option("updated", "Last updated"),
            new Option("name", "Name A–Z"),
            new Option("created", "Created"),
            new Option("runs", "Most runs")
        ));
        model.addAttribute("experimentTotal", snapshot.experiments().size());
        model.addAttribute("runTotal", snapshot.runCount());
        model.addAttribute("rows", pageData);
        model.addAttribute("deleteStats", deleteStats);
        model.addAttribute("pageUrl", listUrl(query, sort));

        prepareDialogs(user.id(), model, openNew != null, editId, deleteId, "list");

        return "experiments/list";
    }

    // ------------------------------------------------------------------
    // Details
    // ------------------------------------------------------------------

    @GetMapping("/experiments/{id}")
    public String detail(
            Authentication authentication,
            @PathVariable("id") long id,
            @RequestParam(name = "status", defaultValue = "all") String status,
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "sort", defaultValue = "newest") String sort,
            @RequestParam(name = "edit", required = false) String openEdit,
            @RequestParam(name = "delete", required = false) String openDelete,
            @RequestParam(name = "newRun", required = false) String openNewRun,
            Model model) {

        User user = currentUser.require(authentication);
        Experiment experiment = experimentService.getExperiment(user.id(), id);
        List<Run> runs = runApi.getRuns(user.id(), id);

        Map<Long, Map<String, Double>> latest = latestMetrics.load(user.id(), runs);
        List<String> keyMetrics = LatestMetrics.keyMetrics(latest, 2);

        Map<String, Long> statusCounts = new LinkedHashMap<>();
        statusCounts.put("all", (long) runs.size());
        for (RunStatus value : RunStatus.values()) {
            statusCounts.put(value.name().toLowerCase(Locale.ROOT),
                runs.stream().filter(r -> r.status() == value).count());
        }

        String query = q.strip();
        String needle = query.toLowerCase(Locale.ROOT);
        String statusFilter = statusCounts.containsKey(status) ? status : "all";

        List<Run> filtered = new ArrayList<>(runs.stream()
            .filter(r -> statusFilter.equals("all")
                || r.status().name().equalsIgnoreCase(statusFilter))
            .filter(r -> needle.isEmpty()
                || r.name().toLowerCase(Locale.ROOT).contains(needle)
                || Long.toString(r.id()).equals(needle.replace("#", "")))
            .toList());

        filtered.sort(runComparator(sort, latest));

        List<Option> sortOptions = new ArrayList<>(List.of(
            new Option("newest", "Start time · newest"),
            new Option("oldest", "Start time · oldest"),
            new Option("duration", "Duration · longest"),
            new Option("name", "Name A–Z")
        ));
        for (String metric : keyMetrics) {
            sortOptions.add(new Option(
                "metric:" + metric,
                metric + (LatestMetrics.lowerIsBetter(metric) ? " · lowest" : " · highest")
            ));
        }

        Instant lastActivity = experiment.updatedAt();
        for (Run run : runs) {
            if (run.startedAt().isAfter(lastActivity)) lastActivity = run.startedAt();
            if (run.endedAt() != null && run.endedAt().isAfter(lastActivity)) lastActivity = run.endedAt();
        }

        model.addAttribute("nav", "experiments");
        model.addAttribute("crumbs", List.of(
            Crumb.link("Experiments", "/experiments"),
            Crumb.current(experiment.name())
        ));
        model.addAttribute("experiment", experiment);
        model.addAttribute("lastActivity", lastActivity);
        model.addAttribute("runTotal", runs.size());
        model.addAttribute("runs", filtered);
        model.addAttribute("latest", latest);
        model.addAttribute("keyMetrics", keyMetrics);
        model.addAttribute("statusCounts", statusCounts);
        model.addAttribute("statusFilter", statusFilter);
        model.addAttribute("statusLabels", statusLabels());
        model.addAttribute("runDialogOpen", openNewRun != null);
        model.addAttribute("runNameMax", RunPagesController.NAME_MAX);
        model.addAttribute("q", query);
        model.addAttribute("sort", sort);
        model.addAttribute("sortOptions", sortOptions);
        model.addAttribute("filtered", !statusFilter.equals("all") || !query.isEmpty());
        model.addAttribute("deleteStats", Map.of(
            experiment.id(), deleteStats(user.id(), experiment, runs)
        ));

        prepareDialogs(
            user.id(), model, false,
            openEdit != null ? id : null,
            openDelete != null ? id : null,
            "detail"
        );

        return "experiments/detail";
    }

    // ------------------------------------------------------------------
    // Create / update / delete
    // ------------------------------------------------------------------

    @PostMapping("/experiments")
    public String create(
            Authentication authentication,
            @ModelAttribute ExperimentForm form,
            RedirectAttributes redirect) {

        User user = currentUser.require(authentication);
        Map<String, String> errors = validate(form);

        if (errors.isEmpty()) {
            try {
                Experiment created = experimentService.create(
                    user.id(), form.name(), form.description()
                );
                redirect.addFlashAttribute("toast", "Experiment created");
                return "redirect:/experiments/" + created.id();

            } catch (ExperimentNameConflictException exception) {
                errors.put("name", "An experiment with this name already exists");
            } catch (IllegalArgumentException exception) {
                errors.put("form", "Something went wrong. Your changes weren’t saved.");
            }
        }

        redirect.addFlashAttribute("experimentForm", form);
        redirect.addFlashAttribute("formErrors", errors);
        return "redirect:/experiments?new=1";
    }

    @PostMapping("/experiments/{id}")
    public String update(
            Authentication authentication,
            @PathVariable("id") long id,
            @ModelAttribute ExperimentForm form,
            RedirectAttributes redirect) {

        User user = currentUser.require(authentication);
        experimentService.getExperiment(user.id(), id); // 404 for someone else's

        Map<String, String> errors = validate(form);

        if (errors.isEmpty()) {
            try {
                experimentService.update(user.id(), id, form.name(), form.description());
                redirect.addFlashAttribute("toast", "Changes saved");
                return "redirect:" + origin(form.origin(), id);

            } catch (ExperimentNameConflictException exception) {
                errors.put("name", "An experiment with this name already exists");
            } catch (IllegalArgumentException exception) {
                errors.put("form", "Something went wrong. Your changes weren’t saved.");
            }
        }

        redirect.addFlashAttribute("experimentForm", form);
        redirect.addFlashAttribute("formErrors", errors);
        return "redirect:" + ("list".equals(form.origin())
            ? "/experiments?edit=" + id
            : "/experiments/" + id + "?edit=1");
    }

    @PostMapping("/experiments/{id}/delete")
    public String delete(
            Authentication authentication,
            @PathVariable("id") long id,
            @RequestParam(name = "confirmName", defaultValue = "") String confirmName,
            @RequestParam(name = "origin", defaultValue = "list") String origin,
            RedirectAttributes redirect) {

        User user = currentUser.require(authentication);
        Experiment experiment = experimentService.getExperiment(user.id(), id);

        if (!experiment.name().equals(confirmName)) {
            redirect.addFlashAttribute("formErrors", Map.of(
                "confirmName", "Type the experiment name exactly to confirm"
            ));
            return "redirect:" + ("detail".equals(origin)
                ? "/experiments/" + id + "?delete=1"
                : "/experiments?delete=" + id);
        }

        // Artifact files live outside the database: collect them before the
        // cascade delete removes their rows, then remove them from disk.
        List<UUID> files = new ArrayList<>();
        for (Run run : runApi.getRuns(user.id(), id)) {
            artifactApi.getArtifacts(user.id(), run.id())
                .forEach(artifact -> files.add(artifact.id()));
        }

        experimentService.delete(user.id(), id);

        for (UUID file : files) {
            try {
                artifactStorage.delete(file);
            } catch (RuntimeException exception) {
                log.warn("Cannot delete artifact file {}", file, exception);
            }
        }

        redirect.addFlashAttribute("toast", "Experiment deleted");
        return "redirect:/experiments";
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Dialog state for the page: which dialog the server opens (no-JS links and
     * validation errors) and the values it is filled with.
     */
    private void prepareDialogs(
            long userId,
            Model model,
            boolean openNew,
            Long editId,
            Long deleteId,
            String origin) {

        Map<String, Object> flash = model.asMap();
        ExperimentForm flashForm = (ExperimentForm) flash.get("experimentForm");

        @SuppressWarnings("unchecked")
        Map<String, String> errors = flash.get("formErrors") instanceof Map<?, ?> map
            ? (Map<String, String>) map
            : Map.of();

        String dialog = null;
        ExperimentForm form = new ExperimentForm("", "", origin);
        Long targetId = null;

        if (deleteId != null) {
            Experiment experiment = experimentService.getExperiment(userId, deleteId);
            dialog = "delete";
            targetId = experiment.id();
            form = new ExperimentForm(experiment.name(), experiment.description(), origin);

            @SuppressWarnings("unchecked")
            Map<Long, DeleteStats> stats = (Map<Long, DeleteStats>) flash.get("deleteStats");
            if (stats != null && !stats.containsKey(targetId)) {
                Map<Long, DeleteStats> copy = new LinkedHashMap<>(stats);
                copy.put(targetId, deleteStats(userId, experiment, runApi.getRuns(userId, targetId)));
                model.addAttribute("deleteStats", copy);
            }

        } else if (editId != null) {
            Experiment experiment = experimentService.getExperiment(userId, editId);
            dialog = "edit";
            targetId = experiment.id();
            form = flashForm != null
                ? flashForm
                : new ExperimentForm(experiment.name(), experiment.description(), origin);

        } else if (openNew) {
            dialog = "create";
            form = flashForm != null ? flashForm : form;
        }

        model.addAttribute("dialog", dialog);
        model.addAttribute("dialogTarget", targetId);
        model.addAttribute("form", form);
        model.addAttribute("errors", errors);
        model.addAttribute("nameMax", NAME_MAX);
        model.addAttribute("descriptionMax", DESCRIPTION_MAX);
        model.addAttribute("origin", origin);
    }

    private Map<String, String> validate(ExperimentForm form) {
        Map<String, String> errors = new LinkedHashMap<>();

        String name = form.name() == null ? "" : form.name().strip();
        String description = form.description() == null ? "" : form.description().strip();

        if (name.isEmpty()) {
            errors.put("name", "Enter a name");
        } else if (name.length() > NAME_MAX) {
            errors.put("name", "Keep it under " + NAME_MAX + " characters");
        }

        if (description.length() > DESCRIPTION_MAX) {
            errors.put("description", "Keep it under " + DESCRIPTION_MAX + " characters");
        }

        return errors;
    }

    private DeleteStats deleteStats(long userId, Experiment experiment, List<Run> runs) {
        long files = 0;
        long bytes = 0;

        for (Run run : runs) {
            for (Artifact artifact : artifactApi.getArtifacts(userId, run.id())) {
                files++;
                bytes += artifact.sizeBytes();
            }
        }

        long running = runs.stream().filter(r -> r.status() == RunStatus.RUNNING).count();

        return new DeleteStats(runs.size(), running, files, fmt.fileSize(bytes));
    }

    private static Comparator<Run> runComparator(
            String sort,
            Map<Long, Map<String, Double>> latest) {

        Comparator<Run> newest = Comparator.comparing(Run::startedAt)
            .thenComparingLong(Run::id)
            .reversed();

        if (sort.startsWith("metric:")) {
            String metric = sort.substring("metric:".length());
            return Comparator.comparing(
                    (Run r) -> latest.getOrDefault(r.id(), Map.of()).get(metric),
                    LatestMetrics.bestFirst(metric))
                .thenComparing(newest);
        }

        return switch (sort) {
            case "oldest" -> newest.reversed();
            case "duration" -> Comparator.comparing(
                    (Run r) -> Duration.between(
                        r.startedAt(),
                        r.endedAt() == null ? Instant.now() : r.endedAt()))
                .reversed()
                .thenComparing(newest);
            case "name" -> Comparator.comparing(Run::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(newest);
            default -> newest;
        };
    }

    private static String listUrl(String q, String sort) {
        return UriComponentsBuilder.fromPath("/experiments")
            .queryParamIfPresent("q", q.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(q))
            .queryParam("sort", sort)
            .build()
            .toUriString();
    }

    private static String origin(String origin, long id) {
        return "list".equals(origin) ? "/experiments" : "/experiments/" + id;
    }

    public record ExperimentForm(String name, String description, String origin) {}

    public record DeleteStats(long runs, long running, long files, String size) {}

    public record Option(String value, String label) {}

    /** Status filter chips, in display order. */
    public static Map<String, String> statusLabels() {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("all", "All");
        labels.put("running", "Running");
        labels.put("finished", "Finished");
        labels.put("failed", "Failed");
        labels.put("cancelled", "Cancelled");
        return labels;
    }
}

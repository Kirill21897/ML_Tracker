package com.mltracker.app.run;

import com.mltracker.app.experiment.ExperimentNotFoundException;
import com.mltracker.app.run.dto.CreateRunRequest;
import com.mltracker.app.run.dto.UpdateRunStatusRequest;
import com.mltracker.app.user.UserApi;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RunController {

    private final RunService runService;
    private final UserApi userApi;

    public RunController(
            RunService runService,
            UserApi userApi) {

        this.runService = runService;
        this.userApi = userApi;
    }

    @PostMapping("/experiments/{id}/runs")
    public ResponseEntity<Run> create(
            Authentication authentication,
            @PathVariable("id") long experimentId,
            @Valid @RequestBody CreateRunRequest request) {

        Run run = runService.createRun(
            currentUserId(authentication),
            experimentId,
            request.name()
        );

        return ResponseEntity
            .created(URI.create("/api/runs/" + run.id()))
            .body(run);
    }

    @GetMapping("/experiments/{id}/runs")
    public List<Run> getAll(
            Authentication authentication,
            @PathVariable("id") long experimentId) {

        return runService.getRuns(
            currentUserId(authentication),
            experimentId
        );
    }

    @GetMapping("/runs/{id}")
    public Run getById(
            Authentication authentication,
            @PathVariable("id") long runId) {

        return runService.getRun(
            currentUserId(authentication),
            runId
        );
    }

    @PutMapping("/runs/{id}/status")
    public Run updateStatus(
            Authentication authentication,
            @PathVariable("id") long runId,
            @Valid @RequestBody UpdateRunStatusRequest request) {

        return runService.updateStatus(
            currentUserId(authentication),
            runId,
            request.status()
        );
    }

    private long currentUserId(
            Authentication authentication) {

        return userApi.findByUsername(
            authentication.getName()
        ).orElseThrow(() ->
            new ResponseStatusException(
                HttpStatus.UNAUTHORIZED
            )
        ).id();
    }

    @ExceptionHandler({
        RunNotFoundException.class,
        ExperimentNotFoundException.class
    })
    public ResponseEntity<Map<String, String>> handleNotFound() {

        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(Map.of("error", "Resource not found"));
    }

    @ExceptionHandler(RunStatusConflictException.class)
    public ResponseEntity<Map<String, String>> handleConflict() {

        return ResponseEntity
            .status(HttpStatus.CONFLICT)
            .body(Map.of(
                "error", "Invalid run status transition"
            ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidInput() {

        return ResponseEntity
            .badRequest()
            .body(Map.of("error", "Invalid input data"));
    }
}
package com.mltracker.app.experiment;

import com.mltracker.app.experiment.dto.ExperimentRequest;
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
@RequestMapping("/api/experiments")
public class ExperimentController {

    private final ExperimentService experimentService;
    private final UserApi userApi;

    public ExperimentController(
            ExperimentService experimentService,
            UserApi userApi) {

        this.experimentService = experimentService;
        this.userApi = userApi;
    }

    @PostMapping
    public ResponseEntity<Experiment> create(
            Authentication authentication,
            @Valid @RequestBody ExperimentRequest request) {

        Experiment experiment = experimentService.create(
            currentUserId(authentication),
            request.name(),
            request.description()
        );

        return ResponseEntity
            .created(URI.create(
                "/api/experiments/" + experiment.id()
            ))
            .body(experiment);
    }

    @GetMapping
    public List<Experiment> getAll(
            Authentication authentication) {

        return experimentService.getAll(
            currentUserId(authentication)
        );
    }

    @GetMapping("/{id}")
    public Experiment getById(
            Authentication authentication,
            @PathVariable("id") long id) {

        return experimentService.getExperiment(
            currentUserId(authentication),
            id
        );
    }

    @PutMapping("/{id}")
    public Experiment update(
            Authentication authentication,
            @PathVariable("id") long id,
            @Valid @RequestBody ExperimentRequest request) {

        return experimentService.update(
            currentUserId(authentication),
            id,
            request.name(),
            request.description()
        );
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            Authentication authentication,
            @PathVariable("id") long id) {

        experimentService.delete(
            currentUserId(authentication),
            id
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

    @ExceptionHandler(ExperimentNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound() {

        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(Map.of("error", "Experiment not found"));
    }

    @ExceptionHandler(ExperimentNameConflictException.class)
    public ResponseEntity<Map<String, String>> handleConflict() {

        return ResponseEntity
            .status(HttpStatus.CONFLICT)
            .body(Map.of(
                "error", "Experiment name already exists"
            ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidInput() {

        return ResponseEntity
            .badRequest()
            .body(Map.of("error", "Invalid input data"));
    }
}
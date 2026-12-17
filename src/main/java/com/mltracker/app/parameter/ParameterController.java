package com.mltracker.app.parameter;

import com.mltracker.app.parameter.dto.LogParameterRequest;
import com.mltracker.app.run.RunNotFoundException;
import com.mltracker.app.user.UserApi;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/runs/{id}/parameters")
public class ParameterController {

    private final ParameterService parameterService;
    private final UserApi userApi;

    public ParameterController(
            ParameterService parameterService,
            UserApi userApi) {

        this.parameterService = parameterService;
        this.userApi = userApi;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logParameter(
            Authentication authentication,
            @PathVariable("id") long runId,
            @Valid @RequestBody LogParameterRequest request) {

        parameterService.logParameter(
            currentUserId(authentication),
            runId,
            request.name(),
            request.value()
        );
    }

    @GetMapping
    public List<Parameter> getParameters(
            Authentication authentication,
            @PathVariable("id") long runId) {

        return parameterService.getParameters(
            currentUserId(authentication),
            runId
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

    @ExceptionHandler(RunNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound() {

        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(Map.of("error", "Run not found"));
    }

    @ExceptionHandler(ParameterConflictException.class)
    public ResponseEntity<Map<String, String>> handleConflict(
            ParameterConflictException exception) {

        return ResponseEntity
            .status(HttpStatus.CONFLICT)
            .body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidInput() {

        return ResponseEntity
            .badRequest()
            .body(Map.of("error", "Invalid input data"));
    }
}
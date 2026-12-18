package com.mltracker.app.metric;

import com.mltracker.app.metric.dto.LogMetricRequest;
import com.mltracker.app.run.RunNotFoundException;
import com.mltracker.app.user.UserApi;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/runs/{id}/metrics")
public class MetricController {

    private final MetricService metricService;
    private final UserApi userApi;

    public MetricController(
            MetricService metricService,
            UserApi userApi
    ) {
        this.metricService = metricService;
        this.userApi = userApi;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logMetric(
            @PathVariable("id") long runId,
            @Valid @RequestBody LogMetricRequest request,
            Authentication authentication
    ) {
        metricService.logMetric(
                currentUserId(authentication),
                runId,
                request.name(),
                request.value(),
                request.step()
        );
    }

    @GetMapping
    public List<Metric> getMetrics(
            @PathVariable("id") long runId,
            @RequestParam(name = "name", required = false)
            String name,
            Authentication authentication
    ) {
        long userId = currentUserId(authentication);

        if (name != null) {
            return metricService.getMetricHistory(
                    userId,
                    runId,
                    name
            );
        }

        return metricService.getMetrics(userId, runId);
    }

    @GetMapping("/latest")
    public List<Metric> getLatestMetrics(
            @PathVariable("id") long runId,
            Authentication authentication
    ) {
        return metricService.getLatestMetrics(
                currentUserId(authentication),
                runId
        );
    }

    private long currentUserId(Authentication authentication) {
        return userApi.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED
                ))
                .id();
    }

    @ExceptionHandler(RunNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleNotFound(
            RunNotFoundException exception
    ) {
        return Map.of("error", "Resource not found");
    }

    @ExceptionHandler(MetricConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleConflict(
            MetricConflictException exception
    ) {
        return Map.of("error", exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleBadRequest(
            IllegalArgumentException exception
    ) {
        return Map.of("error", exception.getMessage());
    }
}
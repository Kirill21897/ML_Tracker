package com.mltracker.app.comparison;

import com.mltracker.app.comparison.dto.ComparisonResponse;
import com.mltracker.app.comparison.dto.MetricHistoryResponse;
import com.mltracker.app.run.RunNotFoundException;
import com.mltracker.app.user.UserApi;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/comparisons")
public class ComparisonController {

    private final ComparisonService comparisonService;
    private final UserApi userApi;

    public ComparisonController(
            ComparisonService comparisonService,
            UserApi userApi
    ) {
        this.comparisonService = comparisonService;
        this.userApi = userApi;
    }

    @GetMapping("/runs")
    public ComparisonResponse compareRuns(
            @RequestParam("runIds") List<Long> runIds,

            @RequestParam(
                    name = "metric",
                    required = false
            )
            String metric,

            @RequestParam(
                    name = "direction",
                    required = false
            )
            ComparisonDirection direction,

            Authentication authentication
    ) {
        return comparisonService.compareRuns(
                currentUserId(authentication),
                runIds,
                metric,
                direction
        );
    }

    @GetMapping("/history")
    public MetricHistoryResponse compareHistory(
            @RequestParam("runIds") List<Long> runIds,
            @RequestParam("metric") String metric,
            Authentication authentication
    ) {
        return comparisonService.compareHistory(
                currentUserId(authentication),
                runIds,
                metric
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

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleBadRequest(
            IllegalArgumentException exception
    ) {
        return Map.of("error", exception.getMessage());
    }
}
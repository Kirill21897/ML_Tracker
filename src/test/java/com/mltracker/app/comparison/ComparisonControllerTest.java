package com.mltracker.app.comparison;

import com.mltracker.app.auth.AuthService;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.metric.MetricService;
import com.mltracker.app.parameter.ParameterService;
import com.mltracker.app.run.RunService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ComparisonControllerTest {

    private static final String USERNAME = "comparison_owner";
    private static final String PASSWORD = "TestPassword123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private ExperimentService experimentService;

    @Autowired
    private RunService runService;

    @Autowired
    private ParameterService parameterService;

    @Autowired
    private MetricService metricService;

    private long userId;
    private long runId1;
    private long runId2;

    @BeforeEach
    void setUp() {
        var user = authService.register(
                USERNAME,
                "Comparison Test User",
                PASSWORD
        );

        userId = user.id();

        var experiment = experimentService.create(
                userId,
                "Comparison Test Experiment",
                "Integration testing"
        );

        runId1 = runService.createRun(
                userId,
                experiment.id(),
                "CatBoost"
        ).id();

        runId2 = runService.createRun(
                userId,
                experiment.id(),
                "LightGBM"
        ).id();

        parameterService.logParameter(
                userId, runId1, "depth", "6"
        );

        parameterService.logParameter(
                userId, runId2, "depth", "8"
        );

        metricService.logMetric(
                userId, runId1, "f1", 0.65, 0
        );

        metricService.logMetric(
                userId, runId1, "f1", 0.89, 2
        );

        metricService.logMetric(
                userId, runId2, "f1", 0.62, 0
        );

        metricService.logMetric(
                userId, runId2, "f1", 0.87, 2
        );

        metricService.logMetric(
                userId, runId1, "loss", 0.21, 2
        );

        metricService.logMetric(
                userId, runId2, "loss", 0.19, 2
        );

        metricService.logMetric(
                userId, runId1, "accuracy", 0.94, 2
        );
    }

    private String runIds() {
        return runId1 + "," + runId2;
    }

    @Test
    void shouldCompareRuns() throws Exception {
        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param("runIds", runIds())
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runs.length()").value(2))
                .andExpect(jsonPath("$.parameterNames[0]")
                        .value("depth"))
                .andExpect(jsonPath("$.runs[0].name")
                        .value("CatBoost"))
                .andExpect(jsonPath("$.runs[0].parameters.depth")
                        .value("6"))
                .andExpect(jsonPath("$.runs[0].metrics.f1.value")
                        .value(0.89))
                .andExpect(jsonPath("$.runs[0].metrics.f1.step")
                        .value(2))
                .andExpect(jsonPath("$.runs[1].name")
                        .value("LightGBM"))
                .andExpect(jsonPath("$.runs[1].metrics.f1.value")
                        .value(0.87));
    }

    @Test
    void shouldMaximizeMetric() throws Exception {
        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param("runIds", runIds())
                        .param("metric", "f1")
                        .param("direction", "MAXIMIZE")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ranking.bestValue")
                        .value(0.89))
                .andExpect(jsonPath("$.ranking.bestRunIds[0]")
                        .value(runId1));
    }

    @Test
    void shouldMinimizeMetric() throws Exception {
        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param("runIds", runIds())
                        .param("metric", "loss")
                        .param("direction", "MINIMIZE")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ranking.bestValue")
                        .value(0.19))
                .andExpect(jsonPath("$.ranking.bestRunIds[0]")
                        .value(runId2));
    }

    @Test
    void shouldReturnAllRunsWithEqualBestValue()
            throws Exception {

        metricService.logMetric(
                userId, runId1, "auc", 0.95, 0
        );

        metricService.logMetric(
                userId, runId2, "auc", 0.95, 0
        );

        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param("runIds", runIds())
                        .param("metric", "auc")
                        .param("direction", "MAXIMIZE")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ranking.bestValue")
                        .value(0.95))
                .andExpect(jsonPath("$.ranking.bestRunIds.length()")
                        .value(2));
    }

    @Test
    void shouldIgnoreRunsWithoutSelectedMetric()
            throws Exception {

        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param("runIds", runIds())
                        .param("metric", "accuracy")
                        .param("direction", "MAXIMIZE")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ranking.bestValue")
                        .value(0.94))
                .andExpect(jsonPath("$.ranking.bestRunIds[0]")
                        .value(runId1))
                .andExpect(jsonPath("$.runs[1].metrics.accuracy")
                        .doesNotExist());
    }

    @Test
    void shouldReturnEmptyRankingForMissingMetric()
            throws Exception {

        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param("runIds", runIds())
                        .param("metric", "unknown_metric")
                        .param("direction", "MAXIMIZE")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ranking.bestRunIds.length()")
                        .value(0));
    }

    @Test
    void shouldCompareMetricHistory() throws Exception {
        mockMvc.perform(
                get("/api/comparisons/history")
                        .param("runIds", runIds())
                        .param("metric", "f1")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metric").value("f1"))
                .andExpect(jsonPath("$.series.length()").value(2))
                .andExpect(jsonPath("$.series[0].points.length()")
                        .value(2))
                .andExpect(jsonPath("$.series[0].points[0].step")
                        .value(0))
                .andExpect(jsonPath("$.series[0].points[1].step")
                        .value(2))
                .andExpect(jsonPath("$.series[0].points[1].value")
                        .value(0.89));
    }

    @Test
    void shouldReturnEmptyHistoryForMissingMetric()
            throws Exception {

        mockMvc.perform(
                get("/api/comparisons/history")
                        .param("runIds", runIds())
                        .param("metric", "accuracy")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series.length()").value(2))
                .andExpect(jsonPath("$.series[0].points.length()")
                        .value(1))
                .andExpect(jsonPath("$.series[1].points.length()")
                        .value(0));
    }

    @Test
    void shouldRejectSingleRun() throws Exception {
        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param("runIds", String.valueOf(runId1))
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectDuplicateRunIds() throws Exception {
        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param(
                                "runIds",
                                runId1 + "," + runId1
                        )
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRequireRankingDirection() throws Exception {
        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param("runIds", runIds())
                        .param("metric", "f1")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldPreventComparisonWithForeignRun()
            throws Exception {

        var otherUser = authService.register(
                "comparison_other",
                "Another User",
                PASSWORD
        );

        var experiment = experimentService.create(
                otherUser.id(),
                "Private Experiment",
                "Private data"
        );

        var foreignRun = runService.createRun(
                otherUser.id(),
                experiment.id(),
                "Private Run"
        );

        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param(
                                "runIds",
                                runId1 + "," + foreignRun.id()
                        )
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isNotFound());

        mockMvc.perform(
                get("/api/comparisons/history")
                        .param(
                                "runIds",
                                runId1 + "," + foreignRun.id()
                        )
                        .param("metric", "f1")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldCompareRunsFromDifferentExperiments()
            throws Exception {

        var experiment = experimentService.create(
                userId,
                "Another Experiment",
                "Cross-experiment comparison"
        );

        var anotherRun = runService.createRun(
                userId,
                experiment.id(),
                "XGBoost"
        );

        mockMvc.perform(
                get("/api/comparisons/runs")
                        .param(
                                "runIds",
                                runId1 + "," + anotherRun.id()
                        )
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runs.length()").value(2))
                .andExpect(jsonPath("$.runs[1].name")
                        .value("XGBoost"));
    }
}
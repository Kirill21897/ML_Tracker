package com.mltracker.app.metric;

import com.mltracker.app.auth.AuthService;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.run.RunService;
import com.mltracker.app.run.RunStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MetricControllerTest {

    private static final String USERNAME = "metrics_owner";
    private static final String PASSWORD = "TestPassword123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private ExperimentService experimentService;

    @Autowired
    private RunService runService;

    private long userId;
    private long runId;

    @BeforeEach
    void setUp() {
        var user = authService.register(
                USERNAME,
                "Metric Test User",
                PASSWORD
        );

        userId = user.id();

        var experiment = experimentService.create(
                userId,
                "Metric Test Experiment",
                "Integration testing"
        );

        var run = runService.createRun(
                userId,
                experiment.id(),
                "Test Run"
        );

        runId = run.id();
    }

    private String endpoint() {
        return "/api/runs/" + runId + "/metrics";
    }

    private ResultActions logMetric(
            String name,
            double value,
            long step
    ) throws Exception {

        return mockMvc.perform(
                post(endpoint())
                        .with(httpBasic(USERNAME, PASSWORD))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "%s",
                                    "value": %s,
                                    "step": %d
                                }
                                """.formatted(name, value, step))
        );
    }

    @Test
    void shouldLogMetric() throws Exception {
        logMetric("accuracy", 0.85, 0)
                .andExpect(status().isNoContent());

        mockMvc.perform(
                get(endpoint())
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("accuracy"))
                .andExpect(jsonPath("$[0].value").value(0.85))
                .andExpect(jsonPath("$[0].step").value(0));
    }

    @Test
    void shouldReturnMetricHistory() throws Exception {
        logMetric("loss", 0.4, 2)
                .andExpect(status().isNoContent());

        logMetric("loss", 0.8, 0)
                .andExpect(status().isNoContent());

        logMetric("loss", 0.6, 1)
                .andExpect(status().isNoContent());

        logMetric("accuracy", 0.9, 0)
                .andExpect(status().isNoContent());

        mockMvc.perform(
                get(endpoint())
                        .param("name", "loss")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].step").value(0))
                .andExpect(jsonPath("$[1].step").value(1))
                .andExpect(jsonPath("$[2].step").value(2));
    }

    @Test
    void shouldReturnLatestMetrics() throws Exception {
        logMetric("accuracy", 0.9, 2)
                .andExpect(status().isNoContent());

        logMetric("accuracy", 0.7, 0)
                .andExpect(status().isNoContent());

        logMetric("loss", 0.4, 1)
                .andExpect(status().isNoContent());

        mockMvc.perform(
                get(endpoint() + "/latest")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("accuracy"))
                .andExpect(jsonPath("$[0].value").value(0.9))
                .andExpect(jsonPath("$[0].step").value(2))
                .andExpect(jsonPath("$[1].name").value("loss"))
                .andExpect(jsonPath("$[1].value").value(0.4));
    }

    @Test
    void shouldAllowIdempotentRequests() throws Exception {
        logMetric("loss", 0.5, 0)
                .andExpect(status().isNoContent());

        logMetric("loss", 0.5, 0)
                .andExpect(status().isNoContent());

        mockMvc.perform(
                get(endpoint())
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void shouldRejectMetricModification() throws Exception {
        logMetric("loss", 0.5, 0)
                .andExpect(status().isNoContent());

        logMetric("loss", 0.9, 0)
                .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectNewMetricsAfterRunCompletion()
            throws Exception {

        runService.updateStatus(
                userId,
                runId,
                RunStatus.FINISHED
        );

        logMetric("loss", 0.5, 0)
                .andExpect(status().isConflict());
    }

    @Test
    void shouldAllowIdempotentRetryAfterCompletion()
            throws Exception {

        logMetric("loss", 0.5, 0)
                .andExpect(status().isNoContent());

        runService.updateStatus(
                userId,
                runId,
                RunStatus.FINISHED
        );

        logMetric("loss", 0.5, 0)
                .andExpect(status().isNoContent());

        mockMvc.perform(
                get(endpoint())
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void shouldRejectNegativeStep() throws Exception {
        logMetric("accuracy", 0.8, -1)
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectMissingValue() throws Exception {
        mockMvc.perform(
                post(endpoint())
                        .with(httpBasic(USERNAME, PASSWORD))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "accuracy",
                                    "step": 0
                                }
                                """)
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectNonFiniteValue() throws Exception {
        mockMvc.perform(
                post(endpoint())
                        .with(httpBasic(USERNAME, PASSWORD))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "loss",
                                    "value": "NaN",
                                    "step": 0
                                }
                                """)
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldPreventAccessToAnotherUsersMetrics()
            throws Exception {

        authService.register(
                "metrics_other",
                "Another User",
                PASSWORD
        );

        mockMvc.perform(
                get(endpoint())
                        .with(httpBasic("metrics_other", PASSWORD))
        )
                .andExpect(status().isNotFound());

        mockMvc.perform(
                get(endpoint() + "/latest")
                        .with(httpBasic("metrics_other", PASSWORD))
        )
                .andExpect(status().isNotFound());

        mockMvc.perform(
                post(endpoint())
                        .with(httpBasic("metrics_other", PASSWORD))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "accuracy",
                                    "value": 0.9,
                                    "step": 0
                                }
                                """)
        )
                .andExpect(status().isNotFound());
    }
}
package com.mltracker.app.web;

import com.mltracker.app.auth.AuthService;
import com.mltracker.app.experiment.Experiment;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.metric.MetricService;
import com.mltracker.app.parameter.ParameterService;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunService;
import com.mltracker.app.user.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ComparePagesTest {

    private static final String PASSWORD = "TestPassword123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private AuthService authService;
    @Autowired private ExperimentService experimentService;
    @Autowired private RunService runService;
    @Autowired private ParameterService parameterService;
    @Autowired private MetricService metricService;

    private User owner;
    private String username;
    private Run a;
    private Run b;
    private Run c;
    private Run d;

    @BeforeEach
    void setUp() {
        username = "cmp_" + Long.toHexString(System.nanoTime());
        owner = authService.register(username, "Compare Owner", PASSWORD);
        Experiment first = experimentService.create(owner.id(), "exp-one", "");
        Experiment second = experimentService.create(owner.id(), "exp-two", "");

        a = runService.createRun(owner.id(), first.id(), "run-a");
        b = runService.createRun(owner.id(), first.id(), "run-b");
        c = runService.createRun(owner.id(), second.id(), "run-c");
        d = runService.createRun(owner.id(), second.id(), "run-d");

        metricService.logMetric(owner.id(), a.id(), "val_accuracy", 0.94, 1);
        metricService.logMetric(owner.id(), b.id(), "val_accuracy", 0.94, 1);
        metricService.logMetric(owner.id(), c.id(), "val_accuracy", 0.93, 1);
        // d never logs val_accuracy
        metricService.logMetric(owner.id(), d.id(), "val_loss", 0.3, 1);

        parameterService.logParameter(owner.id(), a.id(), "model", "resnet50");
        parameterService.logParameter(owner.id(), b.id(), "model", "vit");
        parameterService.logParameter(owner.id(), a.id(), "seed", "42");
        parameterService.logParameter(owner.id(), b.id(), "seed", "42");
    }

    private String ids(Run... runs) {
        return String.join(",", java.util.Arrays.stream(runs).map(r -> Long.toString(r.id())).toList());
    }

    @Test
    void selectPageListsRunsGroupedByExperiment() throws Exception {
        mockMvc.perform(get("/compare").param("runs", ids(a, c)).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("exp-one")))
            .andExpect(content().string(containsString("exp-two")))
            .andExpect(content().string(containsString("Compare 2 runs")));

        mockMvc.perform(get("/compare").param("q", "run-c").with(user(username)))
            .andExpect(content().string(containsString("run-c")))
            .andExpect(content().string(not(containsString(">run-a<"))));
    }

    @Test
    void tiesShareFirstPlaceAndMissingMetricIsNotZero() throws Exception {
        var result = mockMvc.perform(get("/compare/view").param("runs", ids(a, b, c, d))
                .param("metric", "val_accuracy").with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("4 runs from 2 experiments")))
            .andExpect(content().string(containsString("Tie — 2 runs share the best value")))
            .andExpect(content().string(containsString("N/A")))
            .andExpect(content().string(containsString("+0.0100")))
            .andReturn();

        @SuppressWarnings("unchecked")
        List<ComparePagesController.RankRow> ranking =
            (List<ComparePagesController.RankRow>) result.getModelAndView().getModel().get("ranking");
        assertThat(ranking).extracting(ComparePagesController.RankRow::place)
            .containsExactly(1, 1, 3, null);
        assertThat(ranking.getLast().value()).isNull();
    }

    @Test
    void minimizeFlipsTheRanking() throws Exception {
        var result = mockMvc.perform(get("/compare/view").param("runs", ids(a, b, c))
                .param("metric", "val_accuracy").param("dir", "min").param("dirFor", "val_accuracy")
                .with(user(username)))
            .andExpect(status().isOk())
            .andExpect(model().attribute("direction", "MINIMIZE"))
            .andExpect(content().string(containsString("run-c leads")))
            .andReturn();

        @SuppressWarnings("unchecked")
        List<ComparePagesController.RankRow> ranking =
            (List<ComparePagesController.RankRow>) result.getModelAndView().getModel().get("ranking");
        assertThat(ranking.getFirst().column().run().runId()).isEqualTo(c.id());
    }

    @Test
    void lossMetricsDefaultToMinimize() throws Exception {
        mockMvc.perform(get("/compare/view").param("runs", ids(a, d))
                .param("metric", "val_loss").with(user(username)))
            .andExpect(model().attribute("direction", "MINIMIZE"));
    }

    @Test
    void parametersShowDifferencesOnly() throws Exception {
        mockMvc.perform(get("/compare/view").param("runs", ids(a, b)).with(user(username)))
            .andExpect(content().string(containsString("DIFF")))
            .andExpect(content().string(containsString(">seed<")));

        mockMvc.perform(get("/compare/view").param("runs", ids(a, b)).param("diff", "1").with(user(username)))
            .andExpect(content().string(containsString(">model<")))
            .andExpect(content().string(not(containsString(">seed<"))));
    }

    @Test
    void fewerThanTwoRunsShowsMinimumScreen() throws Exception {
        mockMvc.perform(get("/compare/view").param("runs", ids(a)).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Select at least 2 runs")));

        mockMvc.perform(get("/compare/view").param("runs", a.id() + "," + a.id()).with(user(username)))
            .andExpect(content().string(containsString("Select at least 2 runs")));
    }

    @Test
    void moreThanTwentyRunsAreTruncated() throws Exception {
        Experiment many = experimentService.create(owner.id(), "many", "");
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < 21; i++) {
            Run run = runService.createRun(owner.id(), many.id(), "r" + i);
            if (i > 0) joined.append(',');
            joined.append(run.id());
        }

        mockMvc.perform(get("/compare/view").param("runs", joined.toString()).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(model().attribute("toast", "Showing the first 20 runs"))
            .andExpect(content().string(containsString("20 runs from 1 experiment")));
    }

    @Test
    void someoneElsesRunIsNotFound() throws Exception {
        User other = authService.register("o" + username, "Other", PASSWORD);
        Experiment foreign = experimentService.create(other.id(), "private", "");
        Run secret = runService.createRun(other.id(), foreign.id(), "secret");

        mockMvc.perform(get("/compare/view").param("runs", a.id() + "," + secret.id()).with(user(username)))
            .andExpect(status().isNotFound());
    }
}

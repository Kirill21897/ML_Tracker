package com.mltracker.app.web;

import com.mltracker.app.artifact.ArtifactService;
import com.mltracker.app.auth.AuthService;
import com.mltracker.app.experiment.Experiment;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.metric.MetricService;
import com.mltracker.app.parameter.ParameterService;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunService;
import com.mltracker.app.run.RunStatus;
import com.mltracker.app.user.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RunPagesTest {

    private static final String PASSWORD = "TestPassword123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private AuthService authService;
    @Autowired private ExperimentService experimentService;
    @Autowired private RunService runService;
    @Autowired private ParameterService parameterService;
    @Autowired private MetricService metricService;
    @Autowired private ArtifactService artifactService;

    private User owner;
    private String username;
    private Experiment experiment;

    @BeforeEach
    void setUp() {
        username = "run_" + Long.toHexString(System.nanoTime());
        owner = authService.register(username, "Run Owner", PASSWORD);
        experiment = experimentService.create(owner.id(), "runs-exp", "");
    }

    @Test
    void createRunOpensItsOverview() throws Exception {
        MvcResult result = mockMvc.perform(post("/experiments/{id}/runs/new", experiment.id())
                .param("name", " resnet50 ")
                .with(user(username)).with(csrf()))
            .andExpect(flash().attribute("toast", "Run started"))
            .andReturn();

        String location = result.getResponse().getRedirectedUrl();
        assertThat(location).startsWith("/runs/");

        mockMvc.perform(get(location).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("resnet50")))
            .andExpect(content().string(containsString("Finish run")))
            .andExpect(content().string(containsString("No metrics logged")));
    }

    @Test
    void createRunWithBlankNameReopensDialog() throws Exception {
        MvcResult result = mockMvc.perform(post("/experiments/{id}/runs/new", experiment.id())
                .param("name", "  ")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/experiments/" + experiment.id() + "?newRun=1"))
            .andReturn();

        mockMvc.perform(get("/experiments/{id}", experiment.id()).param("newRun", "1")
                .with(user(username)).flashAttrs(result.getFlashMap()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Enter a run name")));
    }

    @Test
    void tabsRenderParametersMetricsAndArtifacts() throws Exception {
        Run run = runService.createRun(owner.id(), experiment.id(), "tabbed");
        parameterService.logParameter(owner.id(), run.id(), "learning_rate", "3e-4");
        metricService.logMetric(owner.id(), run.id(), "val_accuracy", 0.81, 0);
        metricService.logMetric(owner.id(), run.id(), "val_accuracy", 0.93, 1);
        metricService.logMetric(owner.id(), run.id(), "val_loss", 0.4, 1);
        artifactService.upload(owner.id(), run.id(),
            new MockMultipartFile("file", "model.pt", "application/octet-stream", new byte[] {1, 2}));

        mockMvc.perform(get("/runs/{id}", run.id()).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("0.9300")))
            .andExpect(content().string(containsString("learning_rate")))
            .andExpect(content().string(containsString("model.pt")));

        mockMvc.perform(get("/runs/{id}/parameters", run.id()).param("q", "learn").with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("3e-4")))
            .andExpect(content().string(containsString("Add parameter")));

        mockMvc.perform(get("/runs/{id}/metrics", run.id()).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Latest values")))
            .andExpect(content().string(containsString("Higher is better")))
            .andExpect(content().string(containsString("val_loss")));

        mockMvc.perform(get("/runs/{id}/artifacts", run.id()).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("1 artifact · 2 B")))
            .andExpect(content().string(containsString("PyTorch model")))
            .andExpect(content().string(containsString("Drop files here to upload")));
    }

    @Test
    void addParameterRejectsDuplicates() throws Exception {
        Run run = runService.createRun(owner.id(), experiment.id(), "params");

        mockMvc.perform(post("/runs/{id}/parameters", run.id())
                .param("name", "batch_size").param("value", "64")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/runs/" + run.id() + "/parameters"))
            .andExpect(flash().attribute("toast", "Parameter added"));

        MvcResult result = mockMvc.perform(post("/runs/{id}/parameters", run.id())
                .param("name", "batch_size").param("value", "128")
                .with(user(username)).with(csrf()))
            .andExpect(flash().attributeExists("formErrors"))
            .andReturn();

        mockMvc.perform(get("/runs/{id}/parameters", run.id()).with(user(username))
                .flashAttrs(result.getFlashMap()))
            .andExpect(content().string(containsString("This parameter is already set and can’t be changed")));

        assertThat(parameterService.getParameters(owner.id(), run.id()))
            .singleElement().extracting("value").isEqualTo("64");
    }

    @Test
    void logMetricDefaultsToNextStepAndValidatesNumbers() throws Exception {
        Run run = runService.createRun(owner.id(), experiment.id(), "metrics");
        metricService.logMetric(owner.id(), run.id(), "loss", 0.9, 4);

        mockMvc.perform(post("/runs/{id}/metrics", run.id())
                .param("name", "loss").param("value", "0.7").param("step", "")
                .with(user(username)).with(csrf()))
            .andExpect(flash().attribute("toast", "Metric logged"));

        assertThat(metricService.getMetricHistory(owner.id(), run.id(), "loss"))
            .extracting("step").containsExactly(4L, 5L);

        mockMvc.perform(post("/runs/{id}/metrics", run.id())
                .param("name", "loss").param("value", "abc").param("step", "-1")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/runs/" + run.id() + "/metrics?log=1"))
            .andExpect(flash().attribute("formErrors", java.util.Map.of(
                "value", "Enter a number",
                "step", "Step must be a whole number")));
    }

    @Test
    void finishRunClosesItForChanges() throws Exception {
        Run run = runService.createRun(owner.id(), experiment.id(), "to-finish");

        mockMvc.perform(post("/runs/{id}/status", run.id())
                .param("status", "finished").param("tab", "metrics")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/runs/" + run.id() + "/metrics"))
            .andExpect(flash().attribute("toast", "Run finished"));

        assertThat(runService.getRun(owner.id(), run.id()).status()).isEqualTo(RunStatus.FINISHED);

        mockMvc.perform(post("/runs/{id}/status", run.id())
                .param("status", "cancelled")
                .with(user(username)).with(csrf()))
            .andExpect(flash().attribute("toast", RunPagesController.FINISHED_MESSAGE));

        mockMvc.perform(post("/runs/{id}/parameters", run.id())
                .param("name", "late").param("value", "1")
                .with(user(username)).with(csrf()))
            .andExpect(flash().attribute("toast", RunPagesController.FINISHED_MESSAGE));

        mockMvc.perform(get("/runs/{id}/artifacts", run.id()).with(user(username)))
            .andExpect(content().string(containsString("Uploads are closed for finished runs.")))
            .andExpect(content().string(not(containsString("Finish run"))));
    }

    @Test
    void someoneElsesRunIsNotFound() throws Exception {
        User other = authService.register("o" + username, "Other", PASSWORD);
        Experiment foreign = experimentService.create(other.id(), "private", "");
        Run run = runService.createRun(other.id(), foreign.id(), "secret");

        mockMvc.perform(get("/runs/{id}/metrics", run.id()).with(user(username)))
            .andExpect(status().isNotFound());

        mockMvc.perform(post("/runs/{id}/status", run.id())
                .param("status", "cancelled")
                .with(user(username)).with(csrf()))
            .andExpect(status().isNotFound());

        assertThat(runService.getRun(other.id(), run.id()).status()).isEqualTo(RunStatus.RUNNING);
    }
}

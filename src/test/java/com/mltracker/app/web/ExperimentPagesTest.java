package com.mltracker.app.web;

import com.mltracker.app.artifact.Artifact;
import com.mltracker.app.artifact.ArtifactService;
import com.mltracker.app.auth.AuthService;
import com.mltracker.app.experiment.Experiment;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunService;
import com.mltracker.app.run.RunStatus;
import com.mltracker.app.user.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;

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

/**
 * Not @Transactional: experiment deletion removes artifact files after the
 * database commit, so each test cleans up through unique names instead.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ExperimentPagesTest {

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
    private ArtifactService artifactService;

    @Value("${mltracker.artifacts.directory}")
    private String artifactsDirectory;

    private User owner;
    private String username;

    @BeforeEach
    void setUp() {
        username = "exp_" + Long.toHexString(System.nanoTime());
        owner = authService.register(username, "Exp Owner", PASSWORD);
    }

    @Test
    void listShowsExperimentsAndSearch() throws Exception {
        experimentService.create(owner.id(), "image-classifier", "ResNet fine-tuning");
        experimentService.create(owner.id(), "churn-prediction", "Gradient boosting");

        mockMvc.perform(get("/experiments").with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("2 experiments · 0 runs")))
            .andExpect(content().string(containsString("image-classifier")))
            .andExpect(content().string(containsString("churn-prediction")));

        mockMvc.perform(get("/experiments").param("q", "boosting").with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("churn-prediction")))
            .andExpect(content().string(not(containsString(">image-classifier<"))));

        mockMvc.perform(get("/experiments").param("q", "nothing-like-this").with(user(username)))
            .andExpect(content().string(containsString("No experiments match “nothing-like-this”")));
    }

    @Test
    void createRedirectsToEmptyExperimentWithToast() throws Exception {
        MvcResult result = mockMvc.perform(post("/experiments")
                .param("name", "  new-experiment ")
                .param("description", "Something")
                .param("origin", "list")
                .with(user(username)).with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(flash().attribute("toast", "Experiment created"))
            .andReturn();

        String location = result.getResponse().getRedirectedUrl();
        assertThat(location).startsWith("/experiments/");

        mockMvc.perform(get(location).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("new-experiment")))
            .andExpect(content().string(containsString("No runs yet")));
    }

    @Test
    void createWithDuplicateNameReopensDialogWithError() throws Exception {
        experimentService.create(owner.id(), "taken", "");

        MvcResult result = mockMvc.perform(post("/experiments")
                .param("name", "taken")
                .param("description", "")
                .param("origin", "list")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/experiments?new=1"))
            .andReturn();

        mockMvc.perform(get("/experiments").param("new", "1").with(user(username))
                .flashAttrs(result.getFlashMap()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("An experiment with this name already exists")))
            .andExpect(content().string(containsString("data-open=\"true\"")));
    }

    @Test
    void createRejectsBlankName() throws Exception {
        mockMvc.perform(post("/experiments")
                .param("name", "   ")
                .param("description", "")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/experiments?new=1"))
            .andExpect(flash().attributeExists("formErrors"));
    }

    @Test
    void updateRenamesExperiment() throws Exception {
        Experiment experiment = experimentService.create(owner.id(), "old-name", "");

        mockMvc.perform(post("/experiments/{id}", experiment.id())
                .param("name", "renamed")
                .param("description", "Updated")
                .param("origin", "detail")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/experiments/" + experiment.id()))
            .andExpect(flash().attribute("toast", "Changes saved"));

        assertThat(experimentService.getExperiment(owner.id(), experiment.id()).name())
            .isEqualTo("renamed");
    }

    @Test
    void deleteRequiresExactNameAndRemovesArtifactFiles() throws Exception {
        Experiment experiment = experimentService.create(owner.id(), "to-delete", "");
        Run run = runService.createRun(owner.id(), experiment.id(), "run-1");
        Artifact artifact = artifactService.upload(
            owner.id(), run.id(),
            new MockMultipartFile("file", "model.pt", "application/octet-stream", new byte[] {1, 2, 3})
        );

        Path file = Path.of(artifactsDirectory).toAbsolutePath().normalize()
            .resolve(artifact.id().toString());
        assertThat(Files.exists(file)).isTrue();

        mockMvc.perform(post("/experiments/{id}/delete", experiment.id())
                .param("confirmName", "To-Delete")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/experiments?delete=" + experiment.id()));

        assertThat(Files.exists(file)).isTrue();

        mockMvc.perform(post("/experiments/{id}/delete", experiment.id())
                .param("confirmName", "to-delete")
                .with(user(username)).with(csrf()))
            .andExpect(redirectedUrl("/experiments"))
            .andExpect(flash().attribute("toast", "Experiment deleted"));

        assertThat(Files.exists(file)).isFalse();
        assertThat(experimentService.getAll(owner.id())).isEmpty();
    }

    @Test
    void detailFiltersRunsByStatusAndShowsKeyMetrics() throws Exception {
        Experiment experiment = experimentService.create(owner.id(), "filters", "");
        Run running = runService.createRun(owner.id(), experiment.id(), "still-running");
        Run finished = runService.createRun(owner.id(), experiment.id(), "done-run");
        runService.updateStatus(owner.id(), finished.id(), RunStatus.FINISHED);

        mockMvc.perform(get("/experiments/{id}", experiment.id()).with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("still-running")))
            .andExpect(content().string(containsString("done-run")));

        mockMvc.perform(get("/experiments/{id}", experiment.id())
                .param("status", "finished").with(user(username)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("done-run")))
            .andExpect(content().string(not(containsString("still-running"))));

        assertThat(running.status()).isEqualTo(RunStatus.RUNNING);
    }

    @Test
    void someoneElsesExperimentIsNotFound() throws Exception {
        User other = authService.register("o" + username, "Other", PASSWORD);
        Experiment foreign = experimentService.create(other.id(), "private", "");

        mockMvc.perform(get("/experiments/{id}", foreign.id()).with(user(username)))
            .andExpect(status().isNotFound())
            .andExpect(content().string(containsString("We can’t find that page")));

        mockMvc.perform(post("/experiments/{id}/delete", foreign.id())
                .param("confirmName", "private")
                .with(user(username)).with(csrf()))
            .andExpect(status().isNotFound());

        assertThat(experimentService.getAll(other.id())).hasSize(1);
    }
}

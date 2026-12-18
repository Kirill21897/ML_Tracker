package com.mltracker.app.artifact;

import com.mltracker.app.auth.AuthService;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.run.RunService;
import com.mltracker.app.run.RunStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ArtifactControllerTest {

    private static final String USERNAME = "artifact_owner";
    private static final String PASSWORD = "TestPassword123!";

    private static final byte[] FILE_CONTENT =
            "{\"model\":\"CatBoost\"}"
                    .getBytes(StandardCharsets.UTF_8);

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

    private long userId;
    private long runId;

    @BeforeEach
    void setUp() {
        var user = authService.register(
                USERNAME,
                "Artifact Test User",
                PASSWORD
        );

        userId = user.id();

        var experiment = experimentService.create(
                userId,
                "Artifact Test Experiment",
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
        return "/api/runs/" + runId + "/artifacts";
    }

    private ResultActions upload(
            String fileName,
            byte[] content
    ) throws Exception {

        var file = new MockMultipartFile(
                "file",
                fileName,
                "application/octet-stream",
                content
        );

        return mockMvc.perform(
                multipart(endpoint())
                        .file(file)
                        .with(httpBasic(USERNAME, PASSWORD))
                        .with(csrf())
        );
    }

    private UUID getArtifactId() {
        return artifactService
                .getArtifacts(userId, runId)
                .getFirst()
                .id();
    }

    @Test
    void shouldUploadArtifact() throws Exception {
        upload("config.json", FILE_CONTENT)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.fileName")
                        .value("config.json"))
                .andExpect(jsonPath("$.sizeBytes")
                        .value(FILE_CONTENT.length));
    }

    @Test
    void shouldReturnArtifacts() throws Exception {
        upload("config.json", FILE_CONTENT)
                .andExpect(status().isCreated());

        upload("model.txt", FILE_CONTENT)
                .andExpect(status().isCreated());

        mockMvc.perform(
                get(endpoint())
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void shouldReturnArtifactMetadata() throws Exception {
        upload("config.json", FILE_CONTENT)
                .andExpect(status().isCreated());

        UUID artifactId = getArtifactId();

        mockMvc.perform(
                get(endpoint() + "/" + artifactId)
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(artifactId.toString()))
                .andExpect(jsonPath("$.fileName")
                        .value("config.json"));
    }

    @Test
    void shouldDownloadArtifact() throws Exception {
        upload("config.json", FILE_CONTENT)
                .andExpect(status().isCreated());

        UUID artifactId = getArtifactId();

        mockMvc.perform(
                get(endpoint() + "/" + artifactId + "/download")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(header().exists("Content-Disposition"))
                .andExpect(content().bytes(FILE_CONTENT));
    }

    @Test
    void shouldRejectDuplicateArtifact() throws Exception {
        upload("config.json", FILE_CONTENT)
                .andExpect(status().isCreated());

        upload("config.json", FILE_CONTENT)
                .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectEmptyFile() throws Exception {
        upload("empty.txt", new byte[0])
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectInvalidFileName() throws Exception {
        upload("../config.json", FILE_CONTENT)
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectUploadAfterRunCompletion()
            throws Exception {

        runService.updateStatus(
                userId,
                runId,
                RunStatus.FINISHED
        );

        upload("config.json", FILE_CONTENT)
                .andExpect(status().isConflict());
    }

    @Test
    void shouldAllowDownloadAfterRunCompletion()
            throws Exception {

        upload("config.json", FILE_CONTENT)
                .andExpect(status().isCreated());

        UUID artifactId = getArtifactId();

        runService.updateStatus(
                userId,
                runId,
                RunStatus.FINISHED
        );

        mockMvc.perform(
                get(endpoint() + "/" + artifactId + "/download")
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isOk())
                .andExpect(content().bytes(FILE_CONTENT));
    }

    @Test
    void shouldReturnNotFoundForMissingArtifact()
            throws Exception {

        mockMvc.perform(
                get(endpoint() + "/" + UUID.randomUUID())
                        .with(httpBasic(USERNAME, PASSWORD))
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldPreventAccessToAnotherUsersArtifacts()
            throws Exception {

        upload("config.json", FILE_CONTENT)
                .andExpect(status().isCreated());

        UUID artifactId = getArtifactId();

        authService.register(
                "artifact_other",
                "Another User",
                PASSWORD
        );

        mockMvc.perform(
                get(endpoint())
                        .with(httpBasic("artifact_other", PASSWORD))
        )
                .andExpect(status().isNotFound());

        mockMvc.perform(
                get(endpoint() + "/" + artifactId + "/download")
                        .with(httpBasic("artifact_other", PASSWORD))
        )
                .andExpect(status().isNotFound());

        var file = new MockMultipartFile(
                "file",
                "another.json",
                "application/json",
                FILE_CONTENT
        );

        mockMvc.perform(
                multipart(endpoint())
                        .file(file)
                        .with(httpBasic("artifact_other", PASSWORD))
                        .with(csrf())
        )
                .andExpect(status().isNotFound());
    }
}
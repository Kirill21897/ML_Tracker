package com.mltracker.app.experiment;

import com.mltracker.app.auth.AuthService;
import com.mltracker.app.user.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request
    .SecurityMockMvcRequestPostProcessors.*;

import static org.springframework.test.web.servlet.request
    .MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet.result
    .MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExperimentControllerTest {

    private static final String PASSWORD = "TestPassword123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private ExperimentService experimentService;

    private User owner;
    private User anotherUser;

    @BeforeEach
    void setUp() {

        owner = authService.register(
            "experiment_owner",
            "Experiment Owner",
            PASSWORD
        );

        anotherUser = authService.register(
            "another_user",
            "Another User",
            PASSWORD
        );
    }

    @Test
    void shouldCreateExperiment() throws Exception {

        mockMvc.perform(
            post("/api/experiments")
                .with(httpBasic(owner.username(), PASSWORD))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "name": "Classification",
                        "description": "ML experiment"
                    }
                    """)
        )
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.name").value("Classification"))
        .andExpect(jsonPath("$.userId").value(owner.id()));
    }

    @Test
    void shouldReturnOnlyOwnExperiments() throws Exception {

        experimentService.create(
            owner.id(), "Own experiment", ""
        );

        experimentService.create(
            anotherUser.id(), "Foreign experiment", ""
        );

        mockMvc.perform(
            get("/api/experiments")
                .with(httpBasic(owner.username(), PASSWORD))
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].name").value("Own experiment"));
    }

    @Test
    void shouldNotAccessForeignExperiment() throws Exception {

        Experiment experiment = experimentService.create(
            anotherUser.id(), "Foreign experiment", ""
        );

        mockMvc.perform(
            get("/api/experiments/" + experiment.id())
                .with(httpBasic(owner.username(), PASSWORD))
        )
        .andExpect(status().isNotFound());
    }

    @Test
    void shouldNotUpdateForeignExperiment() throws Exception {

        Experiment experiment = experimentService.create(
            anotherUser.id(), "Foreign experiment", ""
        );

        mockMvc.perform(
            put("/api/experiments/" + experiment.id())
                .with(httpBasic(owner.username(), PASSWORD))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "name": "Changed name",
                        "description": ""
                    }
                    """)
        )
        .andExpect(status().isNotFound());
    }

    @Test
    void shouldNotDeleteForeignExperiment() throws Exception {

        Experiment experiment = experimentService.create(
            anotherUser.id(), "Foreign experiment", ""
        );

        mockMvc.perform(
            delete("/api/experiments/" + experiment.id())
                .with(httpBasic(owner.username(), PASSWORD))
                .with(csrf())
        )
        .andExpect(status().isNotFound());
    }

    @Test
    void shouldUpdateOwnExperiment() throws Exception {

        Experiment experiment = experimentService.create(
            owner.id(), "Original", ""
        );

        mockMvc.perform(
            put("/api/experiments/" + experiment.id())
                .with(httpBasic(owner.username(), PASSWORD))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "name": "Updated",
                        "description": "Updated description"
                    }
                    """)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Updated"));
    }

    @Test
    void shouldDeleteOwnExperiment() throws Exception {

        Experiment experiment = experimentService.create(
            owner.id(), "To delete", ""
        );

        mockMvc.perform(
            delete("/api/experiments/" + experiment.id())
                .with(httpBasic(owner.username(), PASSWORD))
                .with(csrf())
        )
        .andExpect(status().isNoContent());

        mockMvc.perform(
            get("/api/experiments/" + experiment.id())
                .with(httpBasic(owner.username(), PASSWORD))
        )
        .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectDuplicateName() throws Exception {

        experimentService.create(
            owner.id(), "Duplicate", ""
        );

        mockMvc.perform(
            post("/api/experiments")
                .with(httpBasic(owner.username(), PASSWORD))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "name": "Duplicate",
                        "description": ""
                    }
                    """)
        )
        .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectUnauthorizedRequest() throws Exception {

        mockMvc.perform(get("/api/experiments"))
            .andExpect(status().isUnauthorized());
    }
}
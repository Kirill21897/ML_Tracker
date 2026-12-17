package com.mltracker.app.parameter;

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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.security.test.web.servlet.request
    .SecurityMockMvcRequestPostProcessors.*;

import static org.springframework.test.web.servlet.request
    .MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet.result
    .MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ParameterControllerTest {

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
    private ParameterApi parameterApi;

    private User owner;
    private User anotherUser;
    private Run run;

    @BeforeEach
    void setUp() {

        owner = authService.register(
            "parameter_owner", "Owner", PASSWORD
        );

        anotherUser = authService.register(
            "parameter_other", "Other User", PASSWORD
        );

        Experiment experiment = experimentService.create(
            owner.id(),
            "Parameter testing",
            ""
        );

        run = runService.createRun(
            owner.id(),
            experiment.id(),
            "CatBoost"
        );
    }

    private ResultActions logParameter(
            User user,
            String value) throws Exception {

        return mockMvc.perform(
            post("/api/runs/" + run.id() + "/parameters")
                .with(httpBasic(user.username(), PASSWORD))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "name": "learning_rate",
                        "value": "%s"
                    }
                    """.formatted(value))
        );
    }

    @Test
    void shouldLogParameter() throws Exception {

        logParameter(owner, "0.03")
            .andExpect(status().isNoContent());

        assertEquals(
            1,
            parameterApi.getParameters(
                owner.id(), run.id()
            ).size()
        );
    }

    @Test
    void shouldGetParameters() throws Exception {

        logParameter(owner, "0.03");

        mockMvc.perform(
            get("/api/runs/" + run.id() + "/parameters")
                .with(httpBasic(owner.username(), PASSWORD))
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].name").value("learning_rate"))
        .andExpect(jsonPath("$[0].value").value("0.03"));
    }

    @Test
    void shouldAllowIdempotentLogging() throws Exception {

        logParameter(owner, "0.03")
            .andExpect(status().isNoContent());

        logParameter(owner, "0.03")
            .andExpect(status().isNoContent());

        assertEquals(
            1,
            parameterApi.getParameters(
                owner.id(), run.id()
            ).size()
        );
    }

    @Test
    void shouldRejectParameterModification() throws Exception {

        logParameter(owner, "0.03");

        logParameter(owner, "0.05")
            .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectNewParameterInFinishedRun()
            throws Exception {

        runService.updateStatus(
            owner.id(), run.id(), RunStatus.FINISHED
        );

        logParameter(owner, "0.03")
            .andExpect(status().isConflict());
    }

    @Test
    void shouldAllowRetryAfterRunCompletion()
            throws Exception {

        logParameter(owner, "0.03")
            .andExpect(status().isNoContent());

        runService.updateStatus(
            owner.id(), run.id(), RunStatus.FINISHED
        );

        logParameter(owner, "0.03")
            .andExpect(status().isNoContent());
    }

    @Test
    void shouldRejectForeignParameterLogging()
            throws Exception {

        logParameter(anotherUser, "0.03")
            .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectForeignParameterReading()
            throws Exception {

        mockMvc.perform(
            get("/api/runs/" + run.id() + "/parameters")
                .with(httpBasic(
                    anotherUser.username(), PASSWORD
                ))
        )
        .andExpect(status().isNotFound());
    }
}
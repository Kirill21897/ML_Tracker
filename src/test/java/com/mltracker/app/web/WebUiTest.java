package com.mltracker.app.web;

import com.mltracker.app.auth.AuthService;
import com.mltracker.app.experiment.Experiment;
import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.metric.MetricService;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunService;
import com.mltracker.app.user.User;
import com.mltracker.app.user.UserApi;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WebUiTest {

    private static final String PASSWORD = "TestPassword123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserApi userApi;

    @Autowired
    private ExperimentService experimentService;

    @Autowired
    private RunService runService;

    @Autowired
    private MetricService metricService;

    private User owner;

    @BeforeEach
    void setUp() {
        owner = authService.register("web_owner", "Web Owner", PASSWORD);
    }

    // ---------- Security: pages vs API ----------

    @Test
    void staticResourcesAndAuthPagesArePublic() throws Exception {
        mockMvc.perform(get("/css/tokens.css")).andExpect(status().isOk());
        mockMvc.perform(get("/assets/logo/ml-tracker-horizontal.svg")).andExpect(status().isOk());
        mockMvc.perform(get("/login"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Sign in")));
        mockMvc.perform(get("/register")).andExpect(status().isOk());
    }

    @Test
    void pagesRedirectToLoginWithoutSession() throws Exception {
        mockMvc.perform(get("/overview"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));
    }

    @Test
    void pagesRedirectToSessionExpiredForStaleSession() throws Exception {
        mockMvc.perform(get("/overview").with(request -> {
                request.setRequestedSessionId("stale-session");
                request.setRequestedSessionIdValid(false);
                return request;
            }))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/session-expired"));
    }

    @Test
    void apiKeepsBasicChallengeForSdk() throws Exception {
        mockMvc.perform(get("/api/experiments"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string("WWW-Authenticate", containsString("Basic")));
    }

    @Test
    void apiAnswersPlain401ToBrowserScripts() throws Exception {
        mockMvc.perform(get("/api/experiments").header("X-Requested-With", "XMLHttpRequest"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().doesNotExist("WWW-Authenticate"));
    }

    // ---------- Sign in / sign out ----------

    @Test
    void formLoginStartsSession() throws Exception {
        mockMvc.perform(post("/login")
                .param("username", "WEB_OWNER")
                .param("password", PASSWORD)
                .with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/overview"));
    }

    @Test
    void failedLoginKeepsUsernameAndShowsError() throws Exception {
        MvcResult result = mockMvc.perform(post("/login")
                .param("username", "web_owner")
                .param("password", "wrong-password-123")
                .with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login?error"))
            .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession();

        mockMvc.perform(get("/login").param("error", "").session(session))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Incorrect username or password")))
            .andExpect(content().string(containsString("value=\"web_owner\"")));
    }

    @Test
    void logoutRedirectsToLogin() throws Exception {
        mockMvc.perform(post("/logout")
                .accept(MediaType.TEXT_HTML)
                .with(user("web_owner"))
                .with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login?logout"));
    }

    // ---------- Registration ----------

    @Test
    void registrationCreatesAccountAndSignsIn() throws Exception {
        MvcResult result = mockMvc.perform(post("/register")
                .param("displayName", "New Person")
                .param("username", "New_Person")
                .param("password", PASSWORD)
                .param("confirmPassword", PASSWORD)
                .with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/register/success"))
            .andReturn();

        assertThat(userApi.findByUsername("new_person")).isPresent();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession();

        mockMvc.perform(get("/register/success").session(session))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Your account is ready")));

        mockMvc.perform(get("/overview").session(session))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Welcome, New Person")));
    }

    @Test
    void registrationShowsFieldErrors() throws Exception {
        mockMvc.perform(post("/register")
                .param("displayName", " ")
                .param("username", "ab")
                .param("password", "short")
                .param("confirmPassword", "different")
                .with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Enter your name")))
            .andExpect(content().string(containsString("Use 3–32 characters: letters, digits or _")))
            .andExpect(content().string(containsString("Use at least 12 characters")))
            .andExpect(content().string(containsString("Passwords don’t match")))
            .andExpect(content().string(not(containsString("value=\"short\""))));

        assertThat(userApi.findByUsername("ab")).isEmpty();
    }

    @Test
    void registrationRejectsTakenUsername() throws Exception {
        mockMvc.perform(post("/register")
                .param("displayName", "Someone")
                .param("username", "web_owner")
                .param("password", PASSWORD)
                .param("confirmPassword", PASSWORD)
                .with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("This username is taken")));
    }

    // ---------- App pages ----------

    @Test
    void overviewShowsWorkspaceData() throws Exception {
        Experiment experiment = experimentService.create(owner.id(), "image-classifier", "ResNet fine-tuning");
        Run run = runService.createRun(owner.id(), experiment.id(), "resnet50-lr3e-4");
        metricService.logMetric(owner.id(), run.id(), "val_accuracy", 0.93171, 0);

        mockMvc.perform(get("/overview").with(user("web_owner")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Recent runs")))
            .andExpect(content().string(containsString("resnet50-lr3e-4")))
            .andExpect(content().string(containsString("image-classifier")))
            .andExpect(content().string(containsString("val_accuracy")))
            .andExpect(content().string(containsString("0.9317")))
            .andExpect(content().string(containsString("RUNNING")))
            .andExpect(content().string(containsString("aria-current=\"page\"")));
    }

    @Test
    void overviewIsEmptyForNewUser() throws Exception {
        mockMvc.perform(get("/overview").with(user("web_owner")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Welcome, Web Owner")))
            .andExpect(content().string(containsString("Create your first experiment")));
    }

    @Test
    void rootRedirectsToOverview() throws Exception {
        mockMvc.perform(get("/").with(user("web_owner")))
            .andExpect(redirectedUrl("/overview"));
    }

    @Test
    void accountShowsProfile() throws Exception {
        mockMvc.perform(get("/account").with(user("web_owner")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("@web_owner")))
            .andExpect(content().string(containsString("Profile editing is coming soon")));
    }

    @Test
    void sdkGuideUsesCurrentUsername() throws Exception {
        mockMvc.perform(get("/sdk").with(user("web_owner")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("username=\"web_owner\"")))
            .andExpect(content().string(containsString("SDK 0.1.0")));
    }

    @Test
    void unknownPageShowsNotFound() throws Exception {
        mockMvc.perform(get("/no-such-page").with(user("web_owner")))
            .andExpect(status().isNotFound());
    }
}

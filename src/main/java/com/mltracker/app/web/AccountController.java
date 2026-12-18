package com.mltracker.app.web;

import com.mltracker.app.artifact.Artifact;
import com.mltracker.app.artifact.ArtifactApi;
import com.mltracker.app.user.User;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
public class AccountController {

    private final CurrentUser currentUser;
    private final Workspace workspace;
    private final ArtifactApi artifactApi;

    public AccountController(
            CurrentUser currentUser,
            Workspace workspace,
            ArtifactApi artifactApi) {

        this.currentUser = currentUser;
        this.workspace = workspace;
        this.artifactApi = artifactApi;
    }

    @GetMapping("/account")
    public String account(Authentication authentication, Model model) {

        User user = currentUser.require(authentication);
        Workspace.Snapshot snapshot = workspace.load(user.id());

        long artifactCount = 0;
        long artifactBytes = 0;

        for (Workspace.RunRow row : snapshot.runs()) {
            for (Artifact artifact : artifactApi.getArtifacts(user.id(), row.run().id())) {
                artifactCount++;
                artifactBytes += artifact.sizeBytes();
            }
        }

        model.addAttribute("nav", "account");
        model.addAttribute("crumbs", List.of(
            Crumb.link("Workspace", "/overview"),
            Crumb.current("Account")
        ));
        model.addAttribute("user", user);
        model.addAttribute("experimentTotal", snapshot.experiments().size());
        model.addAttribute("runTotal", snapshot.runCount());
        model.addAttribute("artifactCount", artifactCount);
        model.addAttribute("artifactBytes", artifactBytes);
        model.addAttribute("lastActivity", snapshot.lastActivity().orElse(null));

        return "account";
    }
}

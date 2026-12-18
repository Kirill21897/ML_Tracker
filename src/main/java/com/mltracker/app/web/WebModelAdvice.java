package com.mltracker.app.web;

import com.mltracker.app.experiment.ExperimentService;
import com.mltracker.app.user.User;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Data every app-layout page needs: the user menu and the sidebar counter. */
@ControllerAdvice(basePackageClasses = WebModelAdvice.class)
public class WebModelAdvice {

    private final CurrentUser currentUser;
    private final ExperimentService experimentService;

    public WebModelAdvice(
            CurrentUser currentUser,
            ExperimentService experimentService) {

        this.currentUser = currentUser;
        this.experimentService = experimentService;
    }

    @ModelAttribute
    public void addLayoutData(
            Authentication authentication,
            Model model) {

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return;
        }

        User user = currentUser.require(authentication);

        model.addAttribute("currentUser", user);
        model.addAttribute(
            "experimentCount",
            experimentService.getAll(user.id()).size()
        );
    }
}

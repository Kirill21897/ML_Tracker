package com.mltracker.app.web;

import com.mltracker.app.auth.AuthService;
import com.mltracker.app.auth.SecurityConfig;
import com.mltracker.app.user.UsernameAlreadyExistsException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Sign-in, registration and session-expired screens (auth layout).
 * Sign-in itself (POST /login) and sign-out (POST /logout) are handled by
 * Spring Security; see {@link SecurityConfig}.
 */
@Controller
public class AuthPageController {

    // Mirrors the backend rules (UserService, AuthService): the backend stays the source of truth.
    static final int PASSWORD_MIN_LENGTH = 12;
    static final int PASSWORD_MAX_BYTES = 72;
    static final int DISPLAY_NAME_MAX_LENGTH = 80;

    private final AuthService authService;
    private final UserDetailsService userDetailsService;
    private final SecurityContextRepository securityContextRepository;

    public AuthPageController(
            AuthService authService,
            UserDetailsService userDetailsService,
            SecurityContextRepository securityContextRepository) {

        this.authService = authService;
        this.userDetailsService = userDetailsService;
        this.securityContextRepository = securityContextRepository;
    }

    @GetMapping("/login")
    public String login(
            Authentication authentication,
            HttpServletRequest request,
            Model model) {

        if (isSignedIn(authentication)) {
            return "redirect:/overview";
        }

        HttpSession session = request.getSession(false);
        String lastUsername = "";

        if (session != null) {
            Object value = session.getAttribute(
                SecurityConfig.LAST_USERNAME_ATTRIBUTE
            );

            if (value instanceof String username) {
                lastUsername = username;
            }

            session.removeAttribute(SecurityConfig.LAST_USERNAME_ATTRIBUTE);
        }

        model.addAttribute("username", lastUsername);
        model.addAttribute("error", request.getParameter("error") != null);
        model.addAttribute("loggedOut", request.getParameter("logout") != null);

        return "auth/login";
    }

    @GetMapping("/session-expired")
    public String sessionExpired(Authentication authentication) {

        if (isSignedIn(authentication)) {
            return "redirect:/overview";
        }

        return "auth/expired";
    }

    @GetMapping("/register")
    public String registerForm(
            Authentication authentication,
            Model model) {

        if (isSignedIn(authentication)) {
            return "redirect:/overview";
        }

        model.addAttribute("form", new RegisterForm("", "", "", ""));
        model.addAttribute("errors", Map.of());
        model.addAttribute("passwordMin", PASSWORD_MIN_LENGTH);

        return "auth/register";
    }

    @PostMapping("/register")
    public String register(
            @ModelAttribute RegisterForm form,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model) {

        Map<String, String> errors = validate(form);

        if (errors.isEmpty()) {
            try {
                authService.register(
                    form.username(),
                    form.displayName(),
                    form.password()
                );

                signIn(form.username(), request, response);

                return "redirect:/register/success";

            } catch (UsernameAlreadyExistsException exception) {
                errors.put("username", "This username is taken");

            } catch (IllegalArgumentException exception) {
                model.addAttribute("formError", true);
            }
        }

        model.addAttribute(
            "form",
            new RegisterForm(
                form.displayName(),
                form.username(),
                "",
                ""
            )
        );
        model.addAttribute("errors", errors);
        model.addAttribute("passwordMin", PASSWORD_MIN_LENGTH);

        return "auth/register";
    }

    @GetMapping("/register/success")
    public String registerSuccess() {
        return "auth/register-success";
    }

    private Map<String, String> validate(RegisterForm form) {

        Map<String, String> errors = new LinkedHashMap<>();

        String displayName = form.displayName() == null
            ? ""
            : form.displayName().strip();

        if (displayName.isEmpty()) {
            errors.put("displayName", "Enter your name");
        } else if (displayName.length() > DISPLAY_NAME_MAX_LENGTH) {
            errors.put(
                "displayName",
                "Keep it under " + DISPLAY_NAME_MAX_LENGTH + " characters"
            );
        }

        String username = form.username() == null
            ? ""
            : form.username().strip().toLowerCase(Locale.ROOT);

        if (!username.matches("[a-z0-9_]{3,32}")) {
            errors.put(
                "username",
                "Use 3–32 characters: letters, digits or _"
            );
        }

        String password = form.password() == null ? "" : form.password();

        if (password.isBlank()
                || password.length() < PASSWORD_MIN_LENGTH) {
            errors.put(
                "password",
                "Use at least " + PASSWORD_MIN_LENGTH + " characters"
            );
        } else if (password.getBytes(StandardCharsets.UTF_8).length
                > PASSWORD_MAX_BYTES) {
            errors.put("password", "Use a shorter password (up to 72 bytes)");
        }

        if (!password.equals(form.confirmPassword())) {
            errors.put("confirmPassword", "Passwords don’t match");
        }

        return errors;
    }

    /** Starts a session for a user who has just registered. */
    private void signIn(
            String username,
            HttpServletRequest request,
            HttpServletResponse response) {

        UserDetails user = userDetailsService.loadUserByUsername(username);

        Authentication authentication =
            UsernamePasswordAuthenticationToken.authenticated(
                user, null, user.getAuthorities()
            );

        if (request.getSession(false) != null) {
            request.changeSessionId();
        }

        SecurityContext context =
            SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        securityContextRepository.saveContext(context, request, response);
    }

    private static boolean isSignedIn(Authentication authentication) {
        return authentication != null
            && authentication.isAuthenticated()
            && !(authentication instanceof AnonymousAuthenticationToken);
    }

    public record RegisterForm(
        String displayName,
        String username,
        String password,
        String confirmPassword
    ) {}
}

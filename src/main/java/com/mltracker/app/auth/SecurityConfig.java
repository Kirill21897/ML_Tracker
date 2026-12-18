package com.mltracker.app.auth;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** Session attribute used to keep the username after a failed sign-in. */
    public static final String LAST_USERNAME_ATTRIBUTE = "mlt.lastUsername";

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityContextRepository securityContextRepository) throws Exception {

        AuthenticationEntryPoint entryPoint = authenticationEntryPoint();

        http.authorizeHttpRequests(auth -> auth

            .dispatcherTypeMatchers(
                DispatcherType.ERROR
            ).permitAll()

            .requestMatchers(
                HttpMethod.GET,
                "/api/health",
                "/api/auth/csrf"
            ).permitAll()

            .requestMatchers(
                HttpMethod.POST,
                "/api/auth/register"
            ).permitAll()

            // Web UI: static resources and pages available without a session
            .requestMatchers(
                "/css/**",
                "/js/**",
                "/fonts/**",
                "/vendor/**",
                "/assets/**",
                "/favicon.ico",
                "/error",
                "/login",
                "/register",
                "/session-expired"
            ).permitAll()

            .anyRequest().authenticated()
        );

        // REST API and Python SDK
        http.httpBasic(basic -> basic
            .authenticationEntryPoint(entryPoint)
        );

        // Web UI
        http.formLogin(form -> form
            .loginPage("/login")
            .defaultSuccessUrl("/overview", false)
            .failureHandler((request, response, exception) -> {
                String username = request.getParameter("username");

                request.getSession().setAttribute(
                    LAST_USERNAME_ATTRIBUTE,
                    username == null ? "" : username
                );

                response.sendRedirect(
                    request.getContextPath() + "/login?error"
                );
            })
        );

        http.logout(logout -> logout
            .logoutUrl("/logout")
            .logoutSuccessUrl("/login?logout")
            .deleteCookies("JSESSIONID")
        );

        http.securityContext(context -> context
            .securityContextRepository(securityContextRepository)
        );

        http.exceptionHandling(exceptions -> exceptions
            .authenticationEntryPoint(entryPoint)
        );

        return http.build();
    }

    /**
     * /api/** keeps HTTP Basic semantics (401 + WWW-Authenticate) for the SDK.
     * Browser scripts mark their requests with X-Requested-With and get a plain 401,
     * so the browser does not show its native credentials dialog.
     * Pages redirect to the sign-in form, or to the "session expired" screen
     * when the browser sent a session that no longer exists.
     */
    private AuthenticationEntryPoint authenticationEntryPoint() {

        BasicAuthenticationEntryPoint basic =
            new BasicAuthenticationEntryPoint();
        basic.setRealmName("ML Tracker");

        AuthenticationEntryPoint plain =
            new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);

        AuthenticationEntryPoint login =
            new LoginUrlAuthenticationEntryPoint("/login");

        AuthenticationEntryPoint expired =
            new LoginUrlAuthenticationEntryPoint("/session-expired");

        return (request, response, exception) -> {

            if (isApiRequest(request)) {

                if ("XMLHttpRequest".equals(
                        request.getHeader("X-Requested-With"))) {

                    plain.commence(request, response, exception);
                } else {
                    basic.commence(request, response, exception);
                }

            } else if (request.getRequestedSessionId() != null
                    && !request.isRequestedSessionIdValid()) {

                expired.commence(request, response, exception);

            } else {
                login.commence(request, response, exception);
            }
        };
    }

    private static boolean isApiRequest(HttpServletRequest request) {

        String path = request.getRequestURI()
            .substring(request.getContextPath().length());

        return path.startsWith("/api/");
    }
}

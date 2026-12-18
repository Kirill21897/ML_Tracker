package com.mltracker.app.web;

import com.mltracker.app.user.User;
import com.mltracker.app.user.UserApi;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Resolves the signed-in user for page controllers. */
@Component
public class CurrentUser {

    private final UserApi userApi;

    public CurrentUser(UserApi userApi) {
        this.userApi = userApi;
    }

    public User require(Authentication authentication) {
        if (authentication == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        return userApi.findByUsername(authentication.getName())
            .orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED)
            );
    }
}

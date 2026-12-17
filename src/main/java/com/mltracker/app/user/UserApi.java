package com.mltracker.app.user;

import java.util.Optional;

public interface UserApi {

    User createUser(String username, String displayName);

    Optional<User> findById(long id);

    Optional<User> findByUsername(String username);
}
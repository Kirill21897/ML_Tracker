package com.mltracker.app.user;

import java.time.Instant;

public record User(
    long id,
    String username,
    String displayName,
    Instant createdAt
) {}
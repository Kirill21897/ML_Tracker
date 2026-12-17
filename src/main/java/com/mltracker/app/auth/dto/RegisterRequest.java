package com.mltracker.app.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

    @NotBlank
    String username,

    @NotBlank
    String displayName,

    @NotBlank
    @Size(min = 12, max = 72)
    String password

) {}
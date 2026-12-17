package com.mltracker.app.parameter.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LogParameterRequest(

    @NotBlank
    @Size(max = 128)
    String name,

    @NotNull
    @Size(max = 4096)
    String value

) {}
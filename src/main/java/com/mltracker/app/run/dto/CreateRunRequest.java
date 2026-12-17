package com.mltracker.app.run.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateRunRequest(

    @NotBlank
    @Size(max = 128)
    String name

) {}
package com.mltracker.app.experiment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExperimentRequest(

    @NotBlank
    @Size(max = 128)
    String name,

    @Size(max = 2000)
    String description

) {}
package com.mltracker.app.metric.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record LogMetricRequest(

        @NotBlank
        @Size(max = 128)
        String name,

        @NotNull
        Double value,

        @NotNull
        @PositiveOrZero
        Long step

) {
}
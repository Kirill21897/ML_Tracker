package com.mltracker.app.run.dto;

import com.mltracker.app.run.RunStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateRunStatusRequest(

    @NotNull
    RunStatus status

) {}
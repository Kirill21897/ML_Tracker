package com.mltracker.app.parameter;

import java.util.List;

public interface ParameterApi {

    List<Parameter> getParameters(
        long userId,
        long runId
    );
}
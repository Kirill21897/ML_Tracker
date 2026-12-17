package com.mltracker.app.run;

import java.util.List;

public interface RunApi extends RunAccessApi {

    Run getRun(long userId, long runId);

    List<Run> getRuns(
        long userId,
        long experimentId
    );

    Run lockRun(long userId, long runId);

    @Override
    default void requireAccess(long userId, long runId) {
        getRun(userId, runId);
    }
}
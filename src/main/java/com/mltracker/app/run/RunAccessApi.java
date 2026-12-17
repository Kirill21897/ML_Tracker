package com.mltracker.app.run;

public interface RunAccessApi {

    void requireAccess(long userId, long runId);
}
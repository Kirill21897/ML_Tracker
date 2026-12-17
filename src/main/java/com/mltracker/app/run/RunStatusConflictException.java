package com.mltracker.app.run;

public class RunStatusConflictException
        extends RuntimeException {

    public RunStatusConflictException() {
        super("Invalid run status transition");
    }
}
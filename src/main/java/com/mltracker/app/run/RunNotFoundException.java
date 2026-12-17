package com.mltracker.app.run;

public class RunNotFoundException
        extends RuntimeException {

    public RunNotFoundException() {
        super("Run not found");
    }
}
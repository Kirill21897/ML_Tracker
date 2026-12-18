package com.mltracker.app.web;

import com.mltracker.app.experiment.ExperimentNotFoundException;
import com.mltracker.app.run.RunNotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Pages: a missing or someone else's experiment/run is a plain 404 (no existence leak). */
@ControllerAdvice(basePackageClasses = NotFoundAdvice.class)
public class NotFoundAdvice {

    @ExceptionHandler({
        ExperimentNotFoundException.class,
        RunNotFoundException.class
    })
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound() {
        return "error/404";
    }
}

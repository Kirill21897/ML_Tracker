package com.mltracker.app.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.webmvc.error.DefaultErrorAttributes;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.WebRequest;

import java.util.Map;
import java.util.UUID;

/**
 * Adds an "Error ID" to error pages of the web UI and writes the same ID to
 * the server log. REST API error bodies (/api/**) are left untouched.
 */
@Component
public class WebErrorAttributes extends DefaultErrorAttributes {

    private static final Logger log =
        LoggerFactory.getLogger(WebErrorAttributes.class);

    @Override
    public Map<String, Object> getErrorAttributes(
            WebRequest webRequest,
            ErrorAttributeOptions options) {

        Map<String, Object> attributes =
            super.getErrorAttributes(webRequest, options);

        Object path = attributes.get("path");

        if (path instanceof String value && value.startsWith("/api/")) {
            return attributes;
        }

        String errorId = UUID.randomUUID().toString().substring(0, 8);
        attributes.put("errorId", errorId);

        Object status = attributes.get("status");

        if (status instanceof Integer code && code >= 500) {
            Throwable error = getError(webRequest);

            log.error(
                "Error ID {}: {} {}",
                errorId,
                code,
                webRequest.getAttribute(
                    "jakarta.servlet.error.request_uri",
                    RequestAttributes.SCOPE_REQUEST
                ),
                error
            );
        }

        return attributes;
    }
}

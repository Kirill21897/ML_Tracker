package com.mltracker.app.web;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Inline SVG icons from static/assets/icons, cached in memory at startup.
 * Used from templates as {@code th:utext="${#icons.svg('nav/overview', 18)}"}:
 * inline SVG inherits currentColor, an img tag would not.
 */
@Component
public class IconRegistry {

    private static final String LOCATION =
        "classpath:static/assets/icons/";

    private final Map<String, String> icons = new HashMap<>();

    public IconRegistry() {
        try {
            Resource[] resources =
                new PathMatchingResourcePatternResolver()
                    .getResources(LOCATION + "**/*.svg");

            for (Resource resource : resources) {
                String url = resource.getURL().toString();
                String name = url.substring(
                    url.indexOf("/assets/icons/") + "/assets/icons/".length(),
                    url.length() - ".svg".length()
                );

                icons.put(
                    name,
                    resource.getContentAsString(StandardCharsets.UTF_8).strip()
                );
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(
                "Cannot load icons", exception
            );
        }
    }

    /** Decorative icon: aria-hidden, as shipped in the asset kit. */
    public String svg(String name, int size) {
        return sized(require(name), size);
    }

    /** Meaningful icon without a text label next to it. */
    public String svg(String name, int size, String label) {
        return sized(require(name), size).replace(
            "aria-hidden=\"true\"",
            "role=\"img\" aria-label=\""
                + HtmlUtils.htmlEscape(label) + "\""
        );
    }

    /** Icon with an extra CSS class (e.g. the RUNNING spinner). */
    public String svgWithClass(String name, int size, String cssClass) {
        return sized(require(name), size).replaceFirst(
            "<svg ",
            "<svg class=\"" + HtmlUtils.htmlEscape(cssClass) + "\" "
        );
    }

    public boolean exists(String name) {
        return icons.containsKey(name);
    }

    private String require(String name) {
        String svg = icons.get(name);

        if (svg == null) {
            throw new IllegalArgumentException("Unknown icon: " + name);
        }

        return svg;
    }

    private static String sized(String svg, int size) {
        return svg.replaceFirst(
            "width=\"24\" height=\"24\"",
            "width=\"" + size + "\" height=\"" + size + "\""
        );
    }
}

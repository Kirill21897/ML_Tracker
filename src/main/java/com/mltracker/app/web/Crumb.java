package com.mltracker.app.web;

/** Breadcrumb item; the last one has no href and is the current page. */
public record Crumb(String label, String href) {

    public static Crumb link(String label, String href) {
        return new Crumb(label, href);
    }

    public static Crumb current(String label) {
        return new Crumb(label, null);
    }
}

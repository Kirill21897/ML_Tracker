package com.mltracker.app.web;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Server-side formatters, available in templates as {@code #mlt}.
 * The same rules live in static/js/format.js; dates rendered here are UTC
 * fallbacks that format.js rewrites into the browser's time zone.
 */
@Component
public class Formats {

    private static final DateTimeFormatter TABLE_DATE =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneOffset.UTC);

    private static final DateTimeFormatter DETAIL_DATE =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneOffset.UTC);

    /** Metric value: 4 decimals, integers without fraction, exponent for tiny/huge. */
    public String metric(Double value) {
        if (value == null || !Double.isFinite(value)) {
            return "—";
        }

        double abs = Math.abs(value);

        if (abs != 0 && (abs < 0.0001 || abs >= 1_000_000)) {
            String exp = String.format(Locale.ROOT, "%.1e", value);
            // 3.2e-05 -> 3.2e-5, 1.0e+06 -> 1.0e6
            return exp.replaceAll("e([+-]?)0*(\\d)", "e$1$2")
                .replace("e+", "e");
        }

        if (value == Math.rint(value)) {
            return String.format(Locale.ROOT, "%.0f", value);
        }

        return new BigDecimal(value)
            .setScale(4, RoundingMode.HALF_UP)
            .toPlainString();
    }

    /** Two most significant units: 1h 42m, 4m 05s, 38s, 2d 03h. */
    public String duration(Instant start, Instant end) {
        if (start == null) {
            return "—";
        }

        Instant until = end == null ? Instant.now() : end;
        return duration(Duration.between(start, until));
    }

    public String duration(Duration duration) {
        long seconds = Math.max(0, duration.toSeconds());

        long days = seconds / 86_400;
        long hours = seconds % 86_400 / 3_600;
        long minutes = seconds % 3_600 / 60;
        long secs = seconds % 60;

        if (days > 0) {
            return days + "d " + pad(hours) + "h";
        }
        if (hours > 0) {
            return hours + "h " + pad(minutes) + "m";
        }
        if (minutes > 0) {
            return minutes + "m " + pad(secs) + "s";
        }
        return secs + "s";
    }

    public String dateTime(Instant instant) {
        return instant == null ? "—" : TABLE_DATE.format(instant);
    }

    public String dateTimeFull(Instant instant) {
        return instant == null ? "—" : DETAIL_DATE.format(instant);
    }

    /** ISO-8601 for {@code <time datetime>}. */
    public String iso(Instant instant) {
        return instant == null ? "" : instant.toString();
    }

    /** Decimal units, one decimal: B, KB, MB, GB. */
    public String fileSize(long bytes) {
        if (bytes < 1000) {
            return bytes + " B";
        }

        String[] units = {"KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = -1;

        while (value >= 1000 && unit < units.length - 1) {
            value /= 1000;
            unit++;
        }

        return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }

    public String count(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    public String percent(long part, long total) {
        if (total == 0) {
            return "0%";
        }
        return String.format(Locale.ROOT, "%.1f%%", part * 100.0 / total);
    }

    public String plural(long count, String one, String many) {
        return count(count) + " " + (count == 1 ? one : many);
    }

    /** Icon, colour group and label of an artifact by file name. */
    public FileTypes.FileType fileType(String fileName) {
        return FileTypes.of(fileName);
    }

    public String initials(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return "?";
        }

        String[] parts = displayName.strip().split("\\s+");
        String first = parts[0].substring(0, 1);
        String last = parts.length > 1
            ? parts[parts.length - 1].substring(0, 1)
            : "";

        return (first + last).toUpperCase(Locale.ROOT);
    }

    private static String pad(long value) {
        return value < 10 ? "0" + value : Long.toString(value);
    }
}

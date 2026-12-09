package com.college.reminder.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * Date/time parsing, formatting, and countdown helpers.
 */
public final class DateTimeUtil {

    public static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH);
    public static final DateTimeFormatter TIME_24_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    public static final DateTimeFormatter TIME_24_SHORT_FMT = DateTimeFormatter.ofPattern("H:mm", Locale.ENGLISH);
    public static final DateTimeFormatter TIME_12_FMT = new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("hh:mm a")
            .toFormatter(Locale.ENGLISH);
    public static final DateTimeFormatter TIME_12_SHORT_FMT = new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("h:mm a")
            .toFormatter(Locale.ENGLISH);
    public static final DateTimeFormatter DISPLAY_DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH);
    public static final DateTimeFormatter SHORT_DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.ENGLISH);

    private DateTimeUtil() {
    }

    public static LocalDate parseDate(String dateText) {
        if (dateText == null || dateText.isBlank()) {
            throw new IllegalArgumentException("Due date is required (format: YYYY-MM-DD).");
        }
        try {
            return LocalDate.parse(dateText.trim(), DATE_FMT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid date format '" + dateText + "'. Expected YYYY-MM-DD (e.g. 2026-12-15).");
        }
    }

    public static LocalTime parseTime(String timeText) {
        if (timeText == null || timeText.isBlank()) {
            throw new IllegalArgumentException("Due time is required (format: HH:mm or hh:mm AM/PM).");
        }
        String trimmed = timeText.trim();
        DateTimeFormatter[] candidates = {
                TIME_24_FMT,
                TIME_24_SHORT_FMT,
                TIME_12_SHORT_FMT,
                TIME_12_FMT
        };
        for (DateTimeFormatter fmt : candidates) {
            try {
                return LocalTime.parse(trimmed, fmt);
            } catch (DateTimeParseException ignored) {
            }
        }
        throw new IllegalArgumentException("Invalid time format '" + timeText + "'. Expected HH:mm (14:30) or h:mm AM/PM (02:30 PM).");
    }

    public static String formatDisplay(LocalDateTime dateTime) {
        return dateTime != null ? dateTime.format(DISPLAY_DATE_TIME_FMT) : "-";
    }

    public static String formatShort(LocalDateTime dateTime) {
        return dateTime != null ? dateTime.format(SHORT_DATE_TIME_FMT) : "-";
    }

    public static String formatDueTime12h(LocalDateTime dateTime) {
        return dateTime != null ? dateTime.format(TIME_12_FMT).toUpperCase() : "-";
    }

    public static String describeTimeRemaining(LocalDateTime target, LocalDateTime now) {
        if (target == null || now == null) {
            return "";
        }
        long minutes = ChronoUnit.MINUTES.between(now, target);
        if (minutes < 0) {
            long overdueMins = Math.abs(minutes);
            if (overdueMins < 60) {
                return overdueMins + " min overdue";
            }
            long hours = overdueMins / 60;
            if (hours < 24) {
                return hours + " hr overdue";
            }
            return (hours / 24) + " day(s) overdue";
        }
        if (minutes == 0) {
            return "Due now";
        }
        if (minutes < 60) {
            return "In " + minutes + " min";
        }
        long hours = minutes / 60;
        long remMins = minutes % 60;
        if (hours < 24) {
            return remMins > 0 ? String.format("In %d hr %d min", hours, remMins) : String.format("In %d hr", hours);
        }
        long days = hours / 24;
        return "In " + days + " day(s)";
    }
}

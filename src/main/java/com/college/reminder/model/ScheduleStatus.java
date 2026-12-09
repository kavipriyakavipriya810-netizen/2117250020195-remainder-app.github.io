package com.college.reminder.model;

/**
 * Execution state of an individual scheduled reminder alert.
 */
public enum ScheduleStatus {
    PENDING,
    TRIGGERED,
    SNOOZED,
    DISMISSED,
    CANCELLED;

    public static ScheduleStatus fromString(String value) {
        if (value == null) {
            return PENDING;
        }
        for (ScheduleStatus s : values()) {
            if (s.name().equalsIgnoreCase(value.trim())) {
                return s;
            }
        }
        return PENDING;
    }
}

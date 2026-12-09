package com.college.reminder.model;

/**
 * Lifecycle status of a reminder task.
 */
public enum TaskStatus {
    PENDING("Pending"),
    COMPLETED("Completed"),
    OVERDUE("Overdue");

    private final String displayName;

    TaskStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static TaskStatus fromString(String value) {
        if (value == null) {
            return PENDING;
        }
        for (TaskStatus s : values()) {
            if (s.name().equalsIgnoreCase(value.trim())) {
                return s;
            }
        }
        return PENDING;
    }
}

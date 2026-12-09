package com.college.reminder.model;

/**
 * Supported college activity categories.
 */
public enum TaskCategory {
    ASSIGNMENT("Assignments"),
    PROJECT("Projects"),
    EXAMINATION("Examinations"),
    COLLEGE_EVENT("College Events"),
    RECORD_SUBMISSION("Record Submissions"),
    SEMINAR("Seminars"),
    OTHER("Other Important Tasks");

    private final String displayName;

    TaskCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static TaskCategory fromString(String value) {
        if (value == null) {
            return OTHER;
        }
        String normalized = value.trim().toUpperCase().replace(' ', '_');
        for (TaskCategory category : values()) {
            if (category.name().equals(normalized) || category.displayName.equalsIgnoreCase(value.trim())) {
                return category;
            }
        }
        return OTHER;
    }
}

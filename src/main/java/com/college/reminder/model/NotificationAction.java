package com.college.reminder.model;

/**
 * User response recorded in notification_history.
 */
public enum NotificationAction {
    NONE,
    SNOOZED,
    DISMISSED,
    COMPLETED;

    public static NotificationAction fromString(String value) {
        if (value == null) {
            return NONE;
        }
        for (NotificationAction a : values()) {
            if (a.name().equalsIgnoreCase(value.trim())) {
                return a;
            }
        }
        return NONE;
    }
}

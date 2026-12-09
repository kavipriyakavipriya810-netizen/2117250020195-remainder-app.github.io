package com.college.reminder.util;

import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;

import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Input validation rules for authentication, reminders, schedules, and settings.
 */
public final class ValidationUtil {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{3,40}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private ValidationUtil() {
    }

    public static void validateRegistration(String username, String fullName, String email, String password) {
        if (isBlank(username) || !USERNAME_PATTERN.matcher(username.trim()).matches()) {
            throw new IllegalArgumentException("Username must be 3-40 characters (letters, numbers, ., _, -).");
        }
        if (isBlank(fullName) || fullName.trim().length() < 2) {
            throw new IllegalArgumentException("Full name must be at least 2 characters.");
        }
        if (!isBlank(email) && !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new IllegalArgumentException("Please enter a valid email address or leave it blank.");
        }
        if (password == null || password.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters long.");
        }
    }

    public static void validateLogin(String username, String password) {
        if (isBlank(username)) {
            throw new IllegalArgumentException("Please enter your username.");
        }
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Please enter your password.");
        }
    }

    public static void validateReminder(Reminder reminder) {
        if (reminder == null) {
            throw new IllegalArgumentException("Reminder details cannot be null.");
        }
        if (isBlank(reminder.getTaskName())) {
            throw new IllegalArgumentException("Task Name is required.");
        }
        if (reminder.getTaskName().trim().length() > 150) {
            throw new IllegalArgumentException("Task Name must not exceed 150 characters.");
        }
        if (isBlank(reminder.getSubjectName())) {
            throw new IllegalArgumentException("Subject Name is required.");
        }
        if (reminder.getSubjectName().trim().length() > 120) {
            throw new IllegalArgumentException("Subject Name must not exceed 120 characters.");
        }
        if (reminder.getCategory() == null) {
            throw new IllegalArgumentException("Category is required.");
        }
        if (reminder.getPriorityLevel() == null) {
            throw new IllegalArgumentException("Priority Level is required.");
        }
        if (reminder.getDueDateTime() == null) {
            throw new IllegalArgumentException("Due Date and Time are required.");
        }

        List<ReminderSchedule> schedules = reminder.getSchedules();
        if (schedules == null || schedules.isEmpty()) {
            throw new IllegalArgumentException("Select at least one reminder alert interval.");
        }
        LocalDateTime due = reminder.getDueDateTime();
        for (ReminderSchedule schedule : schedules) {
            if (schedule.getTriggerDateTime() == null) {
                throw new IllegalArgumentException("Every scheduled reminder must have a valid trigger date/time.");
            }
            if (schedule.getTriggerDateTime().isAfter(due)) {
                throw new IllegalArgumentException("Reminder alert time cannot be after the task's due deadline.");
            }
        }
    }

    public static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }
}

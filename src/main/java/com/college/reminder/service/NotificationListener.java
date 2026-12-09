package com.college.reminder.service;

import com.college.reminder.model.NotificationHistory;
import com.college.reminder.model.ReminderTask;

/**
 * Listener notified on the Swing EDT when a due reminder fires or reminders change.
 */
public interface NotificationListener {

    void onReminderDue(ReminderTask task, NotificationHistory historyEntry, boolean missedAlert);

    default void onRemindersChanged() {
    }
}

package com.college.reminder.service;

import com.college.reminder.dao.NotificationHistoryDao;
import com.college.reminder.hardware.Esp32SerialManager;
import com.college.reminder.model.ApplicationSettings;
import com.college.reminder.model.NotificationAction;
import com.college.reminder.model.NotificationHistory;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.util.DateTimeUtil;
import com.college.reminder.util.DesktopSoundPlayer;

import javax.swing.SwingUtilities;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Coordinates desktop Swing notifications, ESP32 LCD/buzzer alerts,
 * and MySQL notification_history persistence.
 */
public class NotificationService {

    private final NotificationHistoryDao historyDao;
    private final SettingsService settingsService;
    private final Esp32SerialManager serialManager;
    private final List<NotificationListener> listeners = new CopyOnWriteArrayList<>();

    public NotificationService(
            NotificationHistoryDao historyDao,
            SettingsService settingsService,
            Esp32SerialManager serialManager
    ) {
        this.historyDao = historyDao;
        this.settingsService = settingsService;
        this.serialManager = serialManager;
    }

    public void addListener(NotificationListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(NotificationListener listener) {
        listeners.remove(listener);
    }

    public void dispatchReminderNotification(ReminderTask task, boolean missedAlert) {
        ApplicationSettings settings = settingsService.getCurrentSettings(task.getUserId());

        String message = buildNotificationMessage(task, missedAlert);
        boolean hardwareSent = false;
        boolean hardwareAck = false;

        if (serialManager.isConnected()) {
            hardwareSent = true;
            hardwareAck = serialManager.sendReminderAlert(
                    task,
                    settings.isBuzzerEnabled(),
                    settings.getBuzzerDurationMs(),
                    settings.getBuzzerRepeatCount()
            );
            System.out.printf("[LCD] Sent DUE reminder '%s' to 16x2 I2C LCD (ack=%s)%n",
                    task.getTaskName(), hardwareAck);
        }

        NotificationHistory history = new NotificationHistory();
        history.setReminderId(task.getReminderId());
        history.setScheduleId(task.getScheduleId());
        history.setUserId(task.getUserId());
        history.setTaskName(task.getTaskName());
        history.setNotificationMessage(message);
        history.setNotifiedAt(LocalDateTime.now());
        history.setDesktopShown(settings.isDesktopNotificationsEnabled());
        history.setHardwareSent(hardwareSent);
        history.setHardwareAck(hardwareAck);
        history.setActionTaken(NotificationAction.NONE);

        NotificationHistory saved = history;
        try {
            saved = historyDao.record(history);
        } catch (Exception dbEx) {
            System.err.println("[AUTO-ALERT] Warning: failed to persist notification_history: " + dbEx.getMessage());
        }

        System.out.printf(
                "[AUTO-ALERT] Reminder #%d (schedule #%d) DUE: %s | Subject: %s | Priority: %s | Due: %s | DesktopAudio: %s | ESP32Sent: %s%n",
                task.getReminderId(),
                task.getScheduleId(),
                task.getTaskName(),
                task.getSubjectName(),
                task.getPriorityLevel(),
                DateTimeUtil.formatDisplay(task.getDueDateTime()),
                settings.isDesktopNotificationsEnabled() ? "ENABLED" : "DISABLED",
                hardwareSent ? (hardwareAck ? "ACK" : "NO_ACK") : "SKIPPED"
        );

        if (settings.isDesktopNotificationsEnabled()) {
            long soundTriggerId = DesktopSoundPlayer.playReminderChimeAsync(
                    task.getPriorityLevel(),
                    "Auto Reminder #" + task.getReminderId() + ": " + task.getTaskName()
            );
            System.out.printf("[AUTO-ALERT] Playing automatic desktop chime #%d for '%s'%n",
                    soundTriggerId, task.getTaskName());
            final NotificationHistory finalHistory = saved;
            SwingUtilities.invokeLater(() -> {
                for (NotificationListener listener : listeners) {
                    listener.onReminderDue(task, finalHistory, missedAlert);
                }
            });
        } else {
            SwingUtilities.invokeLater(this::notifyRemindersChanged);
        }
    }

    public void recordAction(long historyId, NotificationAction action) {
        if (historyId > 0) {
            historyDao.updateAction(historyId, action);
        }
    }

    public List<NotificationHistory> getRecentHistory(long userId, int limit) {
        return historyDao.findRecentByUser(userId, limit);
    }

    public void notifyRemindersChanged() {
        SwingUtilities.invokeLater(() -> {
            for (NotificationListener listener : listeners) {
                listener.onRemindersChanged();
            }
        });
    }

    /**
     * Updates the 16x2 I2C LCD with the highest-priority active upcoming reminder,
     * or returns it to standby when no pending reminders remain.
     */
    public void syncActiveReminderToLcd(ReminderTask nextActiveTask) {
        if (!serialManager.isConnected()) {
            return;
        }
        if (nextActiveTask != null) {
            boolean ok = serialManager.displayActiveReminder(nextActiveTask);
            System.out.printf("[LCD] Updated 16x2 I2C LCD with active reminder '%s' (ack=%s)%n",
                    nextActiveTask.getTaskName(), ok);
        } else {
            boolean ok = serialManager.clearDisplayAndBuzzer();
            System.out.printf("[LCD] No active reminders left — LCD returned to standby (ack=%s)%n", ok);
        }
    }

    private String buildNotificationMessage(ReminderTask task, boolean missedAlert) {
        String prefix = missedAlert ? "[Missed Alert] " : "";
        return String.format(
                "%s%s (%s) - Due %s [%s]",
                prefix,
                task.getTaskName(),
                task.getSubjectName(),
                DateTimeUtil.formatDisplay(task.getDueDateTime()),
                task.getScheduleLabel()
        );
    }
}

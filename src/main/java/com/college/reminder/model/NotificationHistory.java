package com.college.reminder.model;

import java.time.LocalDateTime;

/**
 * Audit log entry for every reminder alert dispatched to desktop and/or ESP32 hardware.
 */
public class NotificationHistory {

    private long id;
    private long reminderId;
    private Long scheduleId;
    private long userId;
    private String taskName;
    private String notificationMessage;
    private LocalDateTime notifiedAt;
    private boolean desktopShown;
    private boolean hardwareSent;
    private boolean hardwareAck;
    private NotificationAction actionTaken = NotificationAction.NONE;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getReminderId() {
        return reminderId;
    }

    public void setReminderId(long reminderId) {
        this.reminderId = reminderId;
    }

    public Long getScheduleId() {
        return scheduleId;
    }

    public void setScheduleId(Long scheduleId) {
        this.scheduleId = scheduleId;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getNotificationMessage() {
        return notificationMessage;
    }

    public void setNotificationMessage(String notificationMessage) {
        this.notificationMessage = notificationMessage;
    }

    public LocalDateTime getNotifiedAt() {
        return notifiedAt;
    }

    public void setNotifiedAt(LocalDateTime notifiedAt) {
        this.notifiedAt = notifiedAt;
    }

    public boolean isDesktopShown() {
        return desktopShown;
    }

    public void setDesktopShown(boolean desktopShown) {
        this.desktopShown = desktopShown;
    }

    public boolean isHardwareSent() {
        return hardwareSent;
    }

    public void setHardwareSent(boolean hardwareSent) {
        this.hardwareSent = hardwareSent;
    }

    public boolean isHardwareAck() {
        return hardwareAck;
    }

    public void setHardwareAck(boolean hardwareAck) {
        this.hardwareAck = hardwareAck;
    }

    public NotificationAction getActionTaken() {
        return actionTaken;
    }

    public void setActionTaken(NotificationAction actionTaken) {
        this.actionTaken = actionTaken != null ? actionTaken : NotificationAction.NONE;
    }
}

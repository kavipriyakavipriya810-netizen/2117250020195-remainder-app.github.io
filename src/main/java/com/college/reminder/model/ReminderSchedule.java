package com.college.reminder.model;

import java.time.LocalDateTime;

/**
 * Represents a single scheduled alert timestamp belonging to a Reminder.
 * A task can have multiple ReminderSchedule entries (e.g., 1 hr, 30 min, 15 min, custom).
 */
public class ReminderSchedule {

    private long id;
    private long reminderId;
    private LocalDateTime triggerDateTime;
    private int offsetMinutes;
    private String label;
    private ScheduleStatus status;
    private LocalDateTime snoozedUntil;
    private LocalDateTime lastTriggeredAt;

    public ReminderSchedule() {
        this.status = ScheduleStatus.PENDING;
    }

    public ReminderSchedule(LocalDateTime triggerDateTime, int offsetMinutes, String label) {
        this.triggerDateTime = triggerDateTime;
        this.offsetMinutes = offsetMinutes;
        this.label = label;
        this.status = ScheduleStatus.PENDING;
    }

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

    public LocalDateTime getTriggerDateTime() {
        return triggerDateTime;
    }

    public void setTriggerDateTime(LocalDateTime triggerDateTime) {
        this.triggerDateTime = triggerDateTime;
    }

    public int getOffsetMinutes() {
        return offsetMinutes;
    }

    public void setOffsetMinutes(int offsetMinutes) {
        this.offsetMinutes = offsetMinutes;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public ScheduleStatus getStatus() {
        return status;
    }

    public void setStatus(ScheduleStatus status) {
        this.status = status;
    }

    public LocalDateTime getSnoozedUntil() {
        return snoozedUntil;
    }

    public void setSnoozedUntil(LocalDateTime snoozedUntil) {
        this.snoozedUntil = snoozedUntil;
    }

    public LocalDateTime getLastTriggeredAt() {
        return lastTriggeredAt;
    }

    public void setLastTriggeredAt(LocalDateTime lastTriggeredAt) {
        this.lastTriggeredAt = lastTriggeredAt;
    }

    /**
     * Effective trigger time accounts for snooze rescheduling when applicable.
     */
    public LocalDateTime getEffectiveTriggerTime() {
        if (status == ScheduleStatus.SNOOZED && snoozedUntil != null) {
            return snoozedUntil;
        }
        return triggerDateTime;
    }
}

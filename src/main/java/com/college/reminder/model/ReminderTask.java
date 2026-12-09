package com.college.reminder.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Queue element stored inside Java's PriorityQueue.
 * Encapsulates a specific ReminderSchedule alongside its parent Reminder metadata.
 */
public class ReminderTask implements Comparable<ReminderTask> {

    private final long scheduleId;
    private final long reminderId;
    private final long userId;
    private final String taskName;
    private final String taskDescription;
    private final TaskCategory category;
    private final String subjectName;
    private final LocalDateTime dueDateTime;
    private final LocalDateTime triggerDateTime;
    private final PriorityLevel priorityLevel;
    private final String scheduleLabel;
    private final boolean snoozed;

    public ReminderTask(
            long scheduleId,
            long reminderId,
            long userId,
            String taskName,
            String taskDescription,
            TaskCategory category,
            String subjectName,
            LocalDateTime dueDateTime,
            LocalDateTime triggerDateTime,
            PriorityLevel priorityLevel,
            String scheduleLabel,
            boolean snoozed
    ) {
        this.scheduleId = scheduleId;
        this.reminderId = reminderId;
        this.userId = userId;
        this.taskName = taskName;
        this.taskDescription = taskDescription;
        this.category = category;
        this.subjectName = subjectName;
        this.dueDateTime = dueDateTime;
        this.triggerDateTime = triggerDateTime;
        this.priorityLevel = priorityLevel != null ? priorityLevel : PriorityLevel.MEDIUM;
        this.scheduleLabel = scheduleLabel;
        this.snoozed = snoozed;
    }

    public static ReminderTask from(Reminder reminder, ReminderSchedule schedule) {
        return new ReminderTask(
                schedule.getId(),
                reminder.getId(),
                reminder.getUserId(),
                reminder.getTaskName(),
                reminder.getTaskDescription(),
                reminder.getCategory(),
                reminder.getSubjectName(),
                reminder.getDueDateTime(),
                schedule.getEffectiveTriggerTime(),
                reminder.getPriorityLevel(),
                schedule.getLabel(),
                schedule.getStatus() == ScheduleStatus.SNOOZED
        );
    }

    public long getScheduleId() {
        return scheduleId;
    }

    public long getReminderId() {
        return reminderId;
    }

    public long getUserId() {
        return userId;
    }

    public String getTaskName() {
        return taskName;
    }

    public String getTaskDescription() {
        return taskDescription;
    }

    public TaskCategory getCategory() {
        return category;
    }

    public String getSubjectName() {
        return subjectName;
    }

    public LocalDateTime getDueDateTime() {
        return dueDateTime;
    }

    public LocalDateTime getTriggerDateTime() {
        return triggerDateTime;
    }

    public PriorityLevel getPriorityLevel() {
        return priorityLevel;
    }

    public String getScheduleLabel() {
        return scheduleLabel;
    }

    public boolean isSnoozed() {
        return snoozed;
    }

    @Override
    public int compareTo(ReminderTask other) {
        return ReminderTaskComparator.INSTANCE.compare(this, other);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ReminderTask that)) {
            return false;
        }
        return scheduleId == that.scheduleId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(scheduleId);
    }
}

package com.college.reminder.service;

import com.college.reminder.dao.CompletedTaskDao;
import com.college.reminder.dao.ReminderDao;
import com.college.reminder.dao.ReminderScheduleDao;
import com.college.reminder.model.CompletedTask;
import com.college.reminder.model.DashboardStats;
import com.college.reminder.model.NotificationAction;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.ScheduleStatus;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.model.TaskStatus;
import com.college.reminder.scheduler.ReminderScheduler;
import com.college.reminder.util.ValidationUtil;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Business logic layer for managing reminders, multi-interval schedules,
 * PriorityQueue synchronization, snooze/dismiss, and task completion.
 */
public class ReminderService {

    private final ReminderDao reminderDao;
    private final ReminderScheduleDao scheduleDao;
    private final CompletedTaskDao completedTaskDao;
    private final ReminderScheduler scheduler;
    private final NotificationService notificationService;

    public ReminderService(
            ReminderDao reminderDao,
            ReminderScheduleDao scheduleDao,
            CompletedTaskDao completedTaskDao,
            ReminderScheduler scheduler,
            NotificationService notificationService
    ) {
        this.reminderDao = reminderDao;
        this.scheduleDao = scheduleDao;
        this.completedTaskDao = completedTaskDao;
        this.scheduler = scheduler;
        this.notificationService = notificationService;
    }

    public Reminder addReminder(
            long userId,
            String taskName,
            String description,
            TaskCategory category,
            String subjectName,
            LocalDateTime dueDateTime,
            PriorityLevel priority,
            List<Integer> offsetMinutesList,
            List<LocalDateTime> customTriggerTimes
    ) {
        Reminder reminder = buildReminderObject(
                0L, userId, taskName, description, category, subjectName,
                dueDateTime, priority, offsetMinutesList, customTriggerTimes
        );
        ValidationUtil.validateReminder(reminder);

        if (reminderDao.existsDuplicate(userId, reminder.getTaskName(), reminder.getSubjectName(), dueDateTime, null)) {
            throw new IllegalArgumentException(
                    "A reminder for '" + reminder.getTaskName() + "' (" + reminder.getSubjectName()
                            + ") at the exact same deadline already exists."
            );
        }

        Reminder saved = reminderDao.createReminderWithSchedules(reminder);
        scheduler.onReminderSaved(saved);
        syncNextActiveReminderToLcdAsync();
        notificationService.notifyRemindersChanged();
        return saved;
    }

    public Reminder updateReminder(
            long reminderId,
            long userId,
            String taskName,
            String description,
            TaskCategory category,
            String subjectName,
            LocalDateTime dueDateTime,
            PriorityLevel priority,
            List<Integer> offsetMinutesList,
            List<LocalDateTime> customTriggerTimes
    ) {
        Reminder reminder = buildReminderObject(
                reminderId, userId, taskName, description, category, subjectName,
                dueDateTime, priority, offsetMinutesList, customTriggerTimes
        );
        ValidationUtil.validateReminder(reminder);

        if (reminderDao.existsDuplicate(userId, reminder.getTaskName(), reminder.getSubjectName(), dueDateTime, reminderId)) {
            throw new IllegalArgumentException(
                    "Another reminder with the same task name, subject, and deadline already exists."
            );
        }

        Reminder updated = reminderDao.updateReminderWithSchedules(reminder);
        scheduler.onReminderSaved(updated);
        syncNextActiveReminderToLcdAsync();
        notificationService.notifyRemindersChanged();
        return updated;
    }

    public void deleteReminder(long reminderId, long userId) {
        reminderDao.deleteReminder(reminderId, userId);
        scheduler.onReminderRemovedOrCompleted(reminderId);
        syncNextActiveReminderToLcdAsync();
        notificationService.notifyRemindersChanged();
    }

    public void markAsCompleted(long reminderId, long userId, long historyId, String notes) {
        reminderDao.markAsCompleted(reminderId, userId, notes);
        scheduler.onReminderRemovedOrCompleted(reminderId);
        if (historyId > 0) {
            notificationService.recordAction(historyId, NotificationAction.COMPLETED);
        }
        syncNextActiveReminderToLcdAsync();
        notificationService.notifyRemindersChanged();
    }

    public void snoozeReminder(ReminderTask task, long historyId, int snoozeMinutes) {
        scheduler.snoozeTask(task, snoozeMinutes);
        if (historyId > 0) {
            notificationService.recordAction(historyId, NotificationAction.SNOOZED);
        }
        syncNextActiveReminderToLcdAsync();
        notificationService.notifyRemindersChanged();
    }

    public void dismissReminder(ReminderTask task, long historyId) {
        scheduler.dismissTask(task.getScheduleId());
        if (historyId > 0) {
            notificationService.recordAction(historyId, NotificationAction.DISMISSED);
        }
        syncNextActiveReminderToLcdAsync();
        notificationService.notifyRemindersChanged();
    }

    public void syncNextActiveReminderToLcdAsync() {
        List<ReminderTask> snapshot = scheduler.getQueueSnapshot();
        ReminderTask next = snapshot.isEmpty() ? null : snapshot.get(0);
        Thread t = new Thread(() -> notificationService.syncActiveReminderToLcd(next), "esp32-lcd-sync");
        t.setDaemon(true);
        t.start();
    }

    public Optional<Reminder> findById(long reminderId, long userId) {
        return reminderDao.findById(reminderId, userId);
    }

    public List<Reminder> getReminders(
            long userId,
            String searchQuery,
            TaskCategory categoryFilter,
            TaskStatus statusFilter,
            boolean sortAscending
    ) {
        return reminderDao.findFiltered(userId, searchQuery, categoryFilter, statusFilter, sortAscending);
    }

    public List<Reminder> getUpcomingDeadlines(long userId, int limit) {
        List<Reminder> pending = reminderDao.findFiltered(userId, null, null, TaskStatus.PENDING, true);
        if (pending.size() <= limit) {
            return pending;
        }
        return pending.subList(0, limit);
    }

    public List<Reminder> getRemindersForMonth(long userId, int year, int month) {
        return reminderDao.findForMonth(userId, year, month);
    }

    public List<ReminderTask> getTodayReminders(long userId) {
        return scheduleDao.findTodaySchedulesForUser(userId);
    }

    public List<CompletedTask> getCompletedTasks(long userId) {
        return completedTaskDao.findByUser(userId);
    }

    public DashboardStats getDashboardStats(long userId) {
        return reminderDao.getDashboardStats(userId);
    }

    public List<ReminderTask> getPriorityQueueSnapshot() {
        return scheduler.getQueueSnapshot();
    }

    private Reminder buildReminderObject(
            long reminderId,
            long userId,
            String taskName,
            String description,
            TaskCategory category,
            String subjectName,
            LocalDateTime dueDateTime,
            PriorityLevel priority,
            List<Integer> offsetMinutesList,
            List<LocalDateTime> customTriggerTimes
    ) {
        Reminder reminder = new Reminder();
        reminder.setId(reminderId);
        reminder.setUserId(userId);
        reminder.setTaskName(taskName != null ? taskName.trim() : "");
        reminder.setTaskDescription(description != null ? description.trim() : "");
        reminder.setCategory(category);
        reminder.setSubjectName(subjectName != null ? subjectName.trim() : "");
        reminder.setDueDateTime(dueDateTime);
        reminder.setPriorityLevel(priority);
        reminder.setStatus(dueDateTime != null && dueDateTime.isBefore(LocalDateTime.now())
                ? TaskStatus.OVERDUE : TaskStatus.PENDING);

        Map<LocalDateTime, ReminderSchedule> uniqueByTime = new LinkedHashMap<>();

        if (dueDateTime != null && offsetMinutesList != null) {
            for (Integer offset : offsetMinutesList) {
                if (offset == null || offset < 0) {
                    continue;
                }
                LocalDateTime trigger = dueDateTime.minusMinutes(offset);
                String label = formatOffsetLabel(offset);
                ReminderSchedule s = new ReminderSchedule(trigger, offset, label);
                s.setStatus(ScheduleStatus.PENDING);
                uniqueByTime.putIfAbsent(trigger, s);
            }
        }

        if (dueDateTime != null && customTriggerTimes != null) {
            for (LocalDateTime customTime : customTriggerTimes) {
                if (customTime == null) {
                    continue;
                }
                int diffMinutes = (int) java.time.Duration.between(customTime, dueDateTime).toMinutes();
                ReminderSchedule s = new ReminderSchedule(customTime, Math.max(0, diffMinutes), "Custom Alert");
                s.setStatus(ScheduleStatus.PENDING);
                uniqueByTime.putIfAbsent(customTime, s);
            }
        }

        List<ReminderSchedule> schedules = new ArrayList<>(uniqueByTime.values());
        schedules.sort(Comparator.comparing(ReminderSchedule::getTriggerDateTime));
        reminder.setSchedules(schedules);
        return reminder;
    }

    public static String formatOffsetLabel(int offsetMinutes) {
        if (offsetMinutes == 0) {
            return "At deadline";
        }
        if (offsetMinutes < 60) {
            return offsetMinutes + " min before";
        }
        if (offsetMinutes % 60 == 0) {
            int hrs = offsetMinutes / 60;
            return hrs == 1 ? "1 hour before" : hrs + " hours before";
        }
        int hrs = offsetMinutes / 60;
        int rem = offsetMinutes % 60;
        return hrs + " hr " + rem + " min before";
    }
}

package com.college.reminder.scheduler;

import com.college.reminder.dao.ReminderScheduleDao;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.ReminderTaskComparator;
import com.college.reminder.model.ScheduleStatus;
import com.college.reminder.model.TaskStatus;
import com.college.reminder.service.NotificationService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Core PriorityQueue-based reminder scheduler backed by a background ScheduledExecutorService.
 * Orders all upcoming scheduled alerts by earliest trigger date/time and priority level.
 */
public class ReminderScheduler {

    private final PriorityQueue<ReminderTask> queue = new PriorityQueue<>(ReminderTaskComparator.INSTANCE);
    private final Set<Long> queuedScheduleIds = new HashSet<>();
    private final Set<Long> processedScheduleIds = new HashSet<>();
    private final Object queueLock = new Object();

    private final ReminderScheduleDao scheduleDao;
    private final NotificationService notificationService;
    private final Supplier<LocalDateTime> clock;
    private final Consumer<String> errorCallback;

    private ScheduledExecutorService executorService;
    private volatile long activeUserId = -1L;
    private final int pollIntervalSeconds;

    public ReminderScheduler(
            ReminderScheduleDao scheduleDao,
            NotificationService notificationService,
            int pollIntervalSeconds,
            Consumer<String> errorCallback
    ) {
        this(scheduleDao, notificationService, pollIntervalSeconds, LocalDateTime::now, errorCallback);
    }

    public ReminderScheduler(
            ReminderScheduleDao scheduleDao,
            NotificationService notificationService,
            int pollIntervalSeconds,
            Supplier<LocalDateTime> clock,
            Consumer<String> errorCallback
    ) {
        this.scheduleDao = scheduleDao;
        this.notificationService = notificationService;
        this.pollIntervalSeconds = Math.max(1, pollIntervalSeconds);
        this.clock = clock != null ? clock : LocalDateTime::now;
        this.errorCallback = errorCallback != null ? errorCallback : msg -> {};
    }

    public synchronized void startForUser(long userId) {
        stop();
        this.activeUserId = userId;
        reloadFromDatabase(userId);

        executorService = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "reminder-priority-scheduler");
            t.setDaemon(true);
            return t;
        });
        executorService.scheduleWithFixedDelay(
                this::safeProcessDueTasks,
                1,
                pollIntervalSeconds,
                TimeUnit.SECONDS
        );
    }

    public synchronized void stop() {
        this.activeUserId = -1L;
        if (executorService != null) {
            executorService.shutdownNow();
            executorService = null;
        }
        clearQueue();
    }

    public void reloadFromDatabase(long userId) {
        List<ReminderTask> pending = scheduleDao.findActiveQueueTasksForUser(userId);
        synchronized (queueLock) {
            queue.clear();
            queuedScheduleIds.clear();
            processedScheduleIds.clear();
            for (ReminderTask task : pending) {
                enqueueLocked(task);
            }
        }
        // Immediately evaluate any missed reminders after application restart
        safeProcessDueTasks();
    }

    public void onReminderSaved(Reminder reminder) {
        if (reminder == null) {
            return;
        }
        synchronized (queueLock) {
            removeByReminderIdLocked(reminder.getId());
            if (reminder.getStatus() == TaskStatus.COMPLETED) {
                return;
            }
            for (ReminderSchedule schedule : reminder.getSchedules()) {
                if (schedule.getStatus() == ScheduleStatus.PENDING
                        || schedule.getStatus() == ScheduleStatus.SNOOZED) {
                    processedScheduleIds.remove(schedule.getId());
                    enqueueLocked(ReminderTask.from(reminder, schedule));
                }
            }
        }
    }

    public void onReminderRemovedOrCompleted(long reminderId) {
        synchronized (queueLock) {
            removeByReminderIdLocked(reminderId);
        }
    }

    public void snoozeTask(ReminderTask task, int snoozeMinutes) {
        if (task == null || snoozeMinutes <= 0) {
            return;
        }
        LocalDateTime snoozeUntil = clock.get().plusMinutes(snoozeMinutes);
        scheduleDao.snoozeSchedule(task.getScheduleId(), snoozeUntil);

        ReminderTask rescheduled = new ReminderTask(
                task.getScheduleId(),
                task.getReminderId(),
                task.getUserId(),
                task.getTaskName(),
                task.getTaskDescription(),
                task.getCategory(),
                task.getSubjectName(),
                task.getDueDateTime(),
                snoozeUntil,
                task.getPriorityLevel(),
                "Snoozed +" + snoozeMinutes + "m",
                true
        );

        synchronized (queueLock) {
            removeByScheduleIdLocked(task.getScheduleId());
            processedScheduleIds.remove(task.getScheduleId());
            enqueueLocked(rescheduled);
        }
    }

    public void dismissTask(long scheduleId) {
        scheduleDao.updateScheduleStatus(scheduleId, ScheduleStatus.DISMISSED);
        synchronized (queueLock) {
            removeByScheduleIdLocked(scheduleId);
            processedScheduleIds.add(scheduleId);
        }
    }

    /**
     * Evaluates the head of the PriorityQueue and processes all due tasks in priority order.
     */
    public int processDueTasks() {
        LocalDateTime now = clock.get();
        List<ReminderTask> dueTasks = new ArrayList<>();

        synchronized (queueLock) {
            while (!queue.isEmpty()) {
                ReminderTask next = queue.peek();
                if (next.getTriggerDateTime().isAfter(now)) {
                    break;
                }
                queue.poll();
                queuedScheduleIds.remove(next.getScheduleId());
                if (processedScheduleIds.add(next.getScheduleId())) {
                    dueTasks.add(next);
                }
            }
        }

        int dispatchedCount = 0;
        for (ReminderTask task : dueTasks) {
            try {
                boolean claimedInDb = scheduleDao.markTriggeredAtomically(task.getScheduleId(), now);
                if (claimedInDb) {
                    boolean missed = task.getTriggerDateTime().isBefore(now.minusMinutes(2));
                    notificationService.dispatchReminderNotification(task, missed);
                    dispatchedCount++;
                }
            } catch (Exception ex) {
                errorCallback.accept("Failed to dispatch reminder '" + task.getTaskName() + "': " + ex.getMessage());
            }
        }
        return dispatchedCount;
    }

    public List<ReminderTask> getQueueSnapshot() {
        synchronized (queueLock) {
            List<ReminderTask> copy = new ArrayList<>(queue);
            copy.sort(ReminderTaskComparator.INSTANCE);
            return copy;
        }
    }

    public int getQueuedCount() {
        synchronized (queueLock) {
            return queue.size();
        }
    }

    public long getActiveUserId() {
        return activeUserId;
    }

    public void clearQueue() {
        synchronized (queueLock) {
            queue.clear();
            queuedScheduleIds.clear();
            processedScheduleIds.clear();
        }
    }

    private void safeProcessDueTasks() {
        try {
            if (activeUserId > 0) {
                processDueTasks();
            }
        } catch (Exception ex) {
            errorCallback.accept("Scheduler polling error: " + ex.getMessage());
        }
    }

    private void enqueueLocked(ReminderTask task) {
        if (task == null || task.getTriggerDateTime() == null) {
            return;
        }
        if (processedScheduleIds.contains(task.getScheduleId())) {
            return;
        }
        if (queuedScheduleIds.add(task.getScheduleId())) {
            queue.offer(task);
        }
    }

    private void removeByReminderIdLocked(long reminderId) {
        queue.removeIf(t -> {
            if (t.getReminderId() == reminderId) {
                queuedScheduleIds.remove(t.getScheduleId());
                return true;
            }
            return false;
        });
    }

    private void removeByScheduleIdLocked(long scheduleId) {
        queue.removeIf(t -> t.getScheduleId() == scheduleId);
        queuedScheduleIds.remove(scheduleId);
    }
}

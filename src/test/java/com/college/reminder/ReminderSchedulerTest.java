package com.college.reminder;

import com.college.reminder.dao.ApplicationSettingsDao;
import com.college.reminder.dao.NotificationHistoryDao;
import com.college.reminder.dao.ReminderScheduleDao;
import com.college.reminder.hardware.Esp32SerialManager;
import com.college.reminder.model.ApplicationSettings;
import com.college.reminder.model.NotificationHistory;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.ScheduleStatus;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.scheduler.ReminderScheduler;
import com.college.reminder.service.NotificationService;
import com.college.reminder.service.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReminderSchedulerTest {

    private InMemoryScheduleDao fakeScheduleDao;
    private RecordingNotificationService fakeNotificationService;
    private AtomicReference<LocalDateTime> fakeClock;
    private ReminderScheduler scheduler;

    @BeforeEach
    void setUp() {
        fakeClock = new AtomicReference<>(LocalDateTime.of(2026, 12, 15, 8, 55));
        fakeScheduleDao = new InMemoryScheduleDao();
        fakeNotificationService = new RecordingNotificationService();
        scheduler = new ReminderScheduler(
                fakeScheduleDao,
                fakeNotificationService,
                5,
                fakeClock::get,
                err -> { }
        );
    }

    @Test
    void multipleSchedulesFireInOrderWithoutDuplicates() {
        LocalDateTime due = LocalDateTime.of(2026, 12, 15, 10, 0);
        fakeScheduleDao.tasks.add(task(101L, 1L, "Java Assignment", due.minusMinutes(60), due, "1 hour before"));
        fakeScheduleDao.tasks.add(task(102L, 1L, "Java Assignment", due.minusMinutes(30), due, "30 min before"));
        fakeScheduleDao.tasks.add(task(103L, 1L, "Java Assignment", due.minusMinutes(15), due, "15 min before"));

        scheduler.reloadFromDatabase(1L);
        assertEquals(3, scheduler.getQueuedCount());
        assertEquals(0, fakeNotificationService.dispatched.size());

        // 9:00 AM -> first alert fires
        fakeClock.set(LocalDateTime.of(2026, 12, 15, 9, 0));
        assertEquals(1, scheduler.processDueTasks());
        assertEquals(101L, fakeNotificationService.dispatched.get(0).task().getScheduleId());

        // Calling again at 9:01 AM must NOT re-trigger 101L
        fakeClock.set(LocalDateTime.of(2026, 12, 15, 9, 1));
        assertEquals(0, scheduler.processDueTasks());

        // 9:30 AM -> second alert fires
        fakeClock.set(LocalDateTime.of(2026, 12, 15, 9, 30));
        assertEquals(1, scheduler.processDueTasks());
        assertEquals(102L, fakeNotificationService.dispatched.get(1).task().getScheduleId());

        // 9:45 AM -> third alert fires
        fakeClock.set(LocalDateTime.of(2026, 12, 15, 9, 45));
        assertEquals(1, scheduler.processDueTasks());
        assertEquals(103L, fakeNotificationService.dispatched.get(2).task().getScheduleId());
        assertEquals(0, scheduler.getQueuedCount());
    }

    @Test
    void snoozeReschedulesAndFiresAgainAtSnoozedTime() {
        LocalDateTime due = LocalDateTime.of(2026, 12, 15, 10, 0);
        ReminderTask t = task(201L, 5L, "OS Lab Record", LocalDateTime.of(2026, 12, 15, 9, 0), due, "1 hour before");
        fakeScheduleDao.tasks.add(t);
        scheduler.reloadFromDatabase(1L);

        fakeClock.set(LocalDateTime.of(2026, 12, 15, 9, 0));
        assertEquals(1, scheduler.processDueTasks());

        // Snooze 10 minutes -> 9:10 AM
        scheduler.snoozeTask(t, 10);
        assertEquals(1, scheduler.getQueuedCount());

        fakeClock.set(LocalDateTime.of(2026, 12, 15, 9, 5));
        assertEquals(0, scheduler.processDueTasks());

        fakeClock.set(LocalDateTime.of(2026, 12, 15, 9, 10));
        assertEquals(1, scheduler.processDueTasks());
        assertEquals(2, fakeNotificationService.dispatched.size());
        assertTrue(fakeNotificationService.dispatched.get(1).task().isSnoozed());
    }

    @Test
    void updateAndDeleteSynchronizePriorityQueue() {
        Reminder r = new Reminder();
        r.setId(77L);
        r.setUserId(1L);
        r.setTaskName("Database Project");
        r.setSubjectName("DBMS");
        r.setCategory(TaskCategory.PROJECT);
        r.setPriorityLevel(PriorityLevel.HIGH);
        r.setDueDateTime(LocalDateTime.of(2026, 12, 16, 14, 0));

        ReminderSchedule s1 = new ReminderSchedule(LocalDateTime.of(2026, 12, 16, 13, 0), 60, "1 hour before");
        s1.setId(501L);
        r.setSchedules(List.of(s1));

        scheduler.onReminderSaved(r);
        assertEquals(1, scheduler.getQueuedCount());

        scheduler.onReminderRemovedOrCompleted(77L);
        assertEquals(0, scheduler.getQueuedCount());
        assertFalse(fakeNotificationService.dispatched.size() > 0);
    }

    private ReminderTask task(
            long scheduleId,
            long reminderId,
            String name,
            LocalDateTime trigger,
            LocalDateTime due,
            String label
    ) {
        return new ReminderTask(
                scheduleId, reminderId, 1L, name, "Desc",
                TaskCategory.ASSIGNMENT, "CS101", due, trigger,
                PriorityLevel.MEDIUM, label, false
        );
    }

    private static class InMemoryScheduleDao extends ReminderScheduleDao {
        final List<ReminderTask> tasks = new ArrayList<>();
        final Map<Long, ScheduleStatus> statuses = new HashMap<>();

        InMemoryScheduleDao() {
            super(null);
        }

        @Override
        public List<ReminderTask> findActiveQueueTasksForUser(long userId) {
            return new ArrayList<>(tasks);
        }

        @Override
        public boolean markTriggeredAtomically(long scheduleId, LocalDateTime triggeredAt) {
            ScheduleStatus current = statuses.getOrDefault(scheduleId, ScheduleStatus.PENDING);
            if (current == ScheduleStatus.PENDING || current == ScheduleStatus.SNOOZED) {
                statuses.put(scheduleId, ScheduleStatus.TRIGGERED);
                return true;
            }
            return false;
        }

        @Override
        public void snoozeSchedule(long scheduleId, LocalDateTime snoozeUntil) {
            statuses.put(scheduleId, ScheduleStatus.SNOOZED);
        }

        @Override
        public void updateScheduleStatus(long scheduleId, ScheduleStatus status) {
            statuses.put(scheduleId, status);
        }
    }

    private static class RecordingNotificationService extends NotificationService {
        record DispatchRecord(ReminderTask task, boolean missed) {
        }

        final List<DispatchRecord> dispatched = new ArrayList<>();

        RecordingNotificationService() {
            super(
                    new NotificationHistoryDao(null) {
                        @Override
                        public NotificationHistory record(NotificationHistory entry) {
                            entry.setId(1L);
                            return entry;
                        }
                    },
                    new SettingsService(new ApplicationSettingsDao(null)) {
                        @Override
                        public ApplicationSettings getCurrentSettings(long userId) {
                            return new ApplicationSettings(userId);
                        }
                    },
                    new Esp32SerialManager()
            );
        }

        @Override
        public void dispatchReminderNotification(ReminderTask task, boolean missedAlert) {
            dispatched.add(new DispatchRecord(task, missedAlert));
        }
    }
}

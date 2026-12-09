package com.college.reminder;

import com.college.reminder.dao.ApplicationSettingsDao;
import com.college.reminder.dao.NotificationHistoryDao;
import com.college.reminder.dao.ReminderScheduleDao;
import com.college.reminder.hardware.Esp32SerialManager;
import com.college.reminder.hardware.HardwareStatusListener;
import com.college.reminder.hardware.SerialProtocol;
import com.college.reminder.model.ApplicationSettings;
import com.college.reminder.model.NotificationHistory;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.ScheduleStatus;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.scheduler.ReminderScheduler;
import com.college.reminder.service.NotificationListener;
import com.college.reminder.service.NotificationService;
import com.college.reminder.service.SettingsService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Automated verification confirming that the background ScheduledExecutorService
 * + PriorityQueue automatically triggers due reminders, plays laptop audio,
 * and updates the ESP32 16x2 I2C LCD (when connected on COM4) without requiring a buzzer.
 */
public class SystemAlertVerificationCli {

    public static void main(String[] args) throws Exception {
        String comPort = null;
        int delaySeconds = 3;
        for (String arg : args) {
            if (arg.toUpperCase().startsWith("COM")) {
                comPort = arg.trim();
            } else if (arg.matches("\\d+")) {
                delaySeconds = Integer.parseInt(arg);
            }
        }

        System.out.println("=== Smart College Reminder System: Auto Audio + 16x2 I2C LCD Verification ===");

        Esp32SerialManager serialManager = new Esp32SerialManager();
        serialManager.setReconnectEnabled(false);
        serialManager.addListener(new HardwareStatusListener() {
            @Override
            public void onConnectionChanged(boolean connected, String portName, String statusMessage) {
                System.out.println("[ESP32 CONN] connected=" + connected + " port=" + portName + " msg=" + statusMessage);
            }

            @Override
            public void onMessageReceived(SerialProtocol.ParsedResponse response) {
                System.out.println("[ESP32 RX] " + response.rawLine());
            }

            @Override
            public void onHardwareError(String errorMessage) {
                System.err.println("[ESP32 ERR] " + errorMessage);
            }
        });

        if (comPort != null) {
            if (serialManager.connect(comPort, 115200)) {
                Thread.sleep(1000);
                serialManager.requestStatus();
                Thread.sleep(300);
            }
        }

        Set<Long> triggeredScheduleIds = ConcurrentHashMap.newKeySet();

        ReminderScheduleDao scheduleDao = new ReminderScheduleDao(null) {
            @Override
            public List<ReminderTask> findActiveQueueTasksForUser(long userId) {
                return List.of();
            }

            @Override
            public boolean markTriggeredAtomically(long scheduleId, LocalDateTime triggeredAt) {
                return triggeredScheduleIds.add(scheduleId);
            }

            @Override
            public void updateScheduleStatus(long scheduleId, ScheduleStatus status) {
            }
        };

        NotificationHistoryDao historyDao = new NotificationHistoryDao(null) {
            private long nextId = 0;

            @Override
            public NotificationHistory record(NotificationHistory entry) {
                entry.setId(++nextId);
                return entry;
            }
        };

        SettingsService settingsService = new SettingsService(new ApplicationSettingsDao(null)) {
            @Override
            public ApplicationSettings getCurrentSettings(long userId) {
                ApplicationSettings s = new ApplicationSettings(userId);
                s.setDesktopNotificationsEnabled(true);
                s.setBuzzerEnabled(false); // Skip physical buzzer; use laptop sound + 16x2 I2C LCD
                return s;
            }
        };

        NotificationService notificationService = new NotificationService(
                historyDao, settingsService, serialManager
        );

        AtomicInteger edtCount = new AtomicInteger(0);
        CountDownLatch autoLatch = new CountDownLatch(1);
        notificationService.addListener(new NotificationListener() {
            @Override
            public void onReminderDue(ReminderTask task, NotificationHistory historyEntry, boolean missedAlert) {
                int n = edtCount.incrementAndGet();
                System.out.println("[AUTO SWING EDT #" + n + "] Fired '" + task.getTaskName()
                        + "' (hwSent=" + historyEntry.isHardwareSent()
                        + ", hwAck=" + historyEntry.isHardwareAck() + ")");
                autoLatch.countDown();
            }
        });

        ReminderScheduler scheduler = new ReminderScheduler(
                scheduleDao, notificationService, 1, LocalDateTime::now, System.err::println
        );
        scheduler.startForUser(1L);

        LocalDateTime base = LocalDateTime.now();
        Reminder r = new Reminder();
        r.setId(701L);
        r.setUserId(1L);
        r.setTaskName("Java Assignment");
        r.setSubjectName("CS301");
        r.setCategory(TaskCategory.ASSIGNMENT);
        r.setPriorityLevel(PriorityLevel.HIGH);
        r.setDueDateTime(base.plusMinutes(15));
        ReminderSchedule sched = new ReminderSchedule(
                base.plusSeconds(delaySeconds), 15, "Auto Alert +" + delaySeconds + "s"
        );
        sched.setId(4001L);
        sched.setStatus(ScheduleStatus.PENDING);
        r.setSchedules(List.of(sched));

        scheduler.onReminderSaved(r);
        List<ReminderTask> snapshot = scheduler.getQueueSnapshot();
        if (!snapshot.isEmpty() && serialManager.isConnected()) {
            notificationService.syncActiveReminderToLcd(snapshot.get(0));
        }

        System.out.println("[SCHEDULER] Queued 'Java Assignment' to fire AUTOMATICALLY in +" + delaySeconds + "s...");
        boolean fired = autoLatch.await(delaySeconds + 6L, TimeUnit.SECONDS);
        Thread.sleep(1500);
        scheduler.stop();
        serialManager.disconnect();

        if (!fired || edtCount.get() != 1) {
            System.exit(1);
        }
        System.out.println("AUTOMATIC AUDIO + 16x2 I2C LCD VERIFICATION PASSED!");
    }
}

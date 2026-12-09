package com.college.reminder.demo;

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
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Simple, easy-to-edit demo of the Smart College Reminder System:
 *   1. Connects to ESP32 over USB Serial (I2C LCD on SDA=GPIO21, SCL=GPIO22).
 *   2. Schedules a reminder in PriorityQueue that triggers AUTOMATICALLY.
 *   3. Plays automatic laptop/system sound AND updates the 16x2 I2C LCD.
 */
public class SimpleReminderLcdDemo {

    // ========================================================================
    // EASY-TO-EDIT CONFIGURATION (Change any values here!)
    // ========================================================================
    public static final String        REMINDER_TITLE        = "JAVA ASSIGNMENT"; // LCD Line 1 (max 16 chars)
    public static final String        REMINDER_MESSAGE      = "DUE: 10:00 AM";   // LCD Line 2 (max 16 chars)
    public static final String        SUBJECT_NAME          = "CS301";
    public static final PriorityLevel PRIORITY              = PriorityLevel.HIGH;
    public static final int           TRIGGER_DELAY_SECONDS = 5;                 // Fires automatically after 5s

    public static final String        ESP32_SERIAL_PORT     = "COM4";            // Leave "" to auto-pick first port
    public static final int           SERIAL_BAUD_RATE      = 115200;
    public static final boolean       SHOW_SWING_POPUP      = true;
    // ========================================================================

    public static void main(String[] args) throws Exception {
        boolean autoExit = args.length > 0 && "--auto-exit".equalsIgnoreCase(args[0]);
        try {
            UIManager.setLookAndFeel(new FlatLightLaf());
        } catch (Exception ignored) {
        }

        System.out.println("=== Smart College Reminder System: Simple Auto-Sound + 16x2 I2C LCD Demo ===");

        // 1. Setup ESP32 Serial Manager
        Esp32SerialManager serialManager = new Esp32SerialManager();
        serialManager.setReconnectEnabled(false);
        serialManager.addListener(new HardwareStatusListener() {
            @Override
            public void onConnectionChanged(boolean connected, String portName, String statusMessage) {
                System.out.println("[ESP32] connected=" + connected + " port=" + portName + " (" + statusMessage + ")");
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

        String portToUse = resolvePort(serialManager, ESP32_SERIAL_PORT);
        if (!portToUse.isBlank()) {
            if (serialManager.connect(portToUse, SERIAL_BAUD_RATE)) {
                Thread.sleep(1000);
                serialManager.scanI2cBus();
                Thread.sleep(250);
                serialManager.runLcdContrastTest();
                Thread.sleep(500);
                serialManager.sendLcdTest("SMART REMINDER", "LINE 2 TEST OK!");
                Thread.sleep(400);
                serialManager.requestStatus();
                Thread.sleep(300);
            }
        } else {
            System.out.println("[ESP32] No COM port detected — continuing with automatic laptop audio only.");
        }

        // 2. Setup lightweight in-memory stores + NotificationService + PriorityQueue Scheduler
        Set<Long> triggeredIds = ConcurrentHashMap.newKeySet();
        ReminderScheduleDao scheduleDao = new ReminderScheduleDao(null) {
            @Override
            public List<ReminderTask> findActiveQueueTasksForUser(long userId) {
                return List.of();
            }

            @Override
            public boolean markTriggeredAtomically(long scheduleId, LocalDateTime triggeredAt) {
                return triggeredIds.add(scheduleId);
            }

            @Override
            public void updateScheduleStatus(long scheduleId, ScheduleStatus status) {
            }
        };

        NotificationHistoryDao historyDao = new NotificationHistoryDao(null) {
            private long seq = 0;

            @Override
            public NotificationHistory record(NotificationHistory entry) {
                entry.setId(++seq);
                return entry;
            }
        };

        SettingsService settingsService = new SettingsService(new ApplicationSettingsDao(null)) {
            @Override
            public ApplicationSettings getCurrentSettings(long userId) {
                ApplicationSettings s = new ApplicationSettings(userId);
                s.setDesktopNotificationsEnabled(true); // Automatic laptop sound ON
                s.setBuzzerEnabled(false);              // Physical buzzer OFF
                return s;
            }
        };

        NotificationService notificationService = new NotificationService(historyDao, settingsService, serialManager);
        CountDownLatch firedLatch = new CountDownLatch(1);
        final javax.swing.JDialog[] activeDialog = new javax.swing.JDialog[1];

        notificationService.addListener(new NotificationListener() {
            @Override
            public void onReminderDue(ReminderTask task, NotificationHistory historyEntry, boolean missedAlert) {
                // Ensure the custom REMINDER_MESSAGE is also displayed on LCD Line 2
                if (serialManager.isConnected()) {
                    new Thread(() -> {
                        boolean lcdAck = serialManager.sendLcdTest(REMINDER_TITLE, REMINDER_MESSAGE);
                        System.out.println("[DEMO LCD] Displayed '" + REMINDER_TITLE + "' / '" + REMINDER_MESSAGE + "' (ack=" + lcdAck + ")");
                    }, "demo-lcd-write").start();
                }

                if (SHOW_SWING_POPUP) {
                    JOptionPane pane = new JOptionPane(
                            REMINDER_TITLE + "\n" + REMINDER_MESSAGE + "\nSubject: " + task.getSubjectName(),
                            JOptionPane.INFORMATION_MESSAGE
                    );
                    javax.swing.JDialog dialog = pane.createDialog(null, "College Reminder Alert");
                    dialog.setDefaultCloseOperation(javax.swing.JDialog.DISPOSE_ON_CLOSE);
                    dialog.setAlwaysOnTop(true);
                    dialog.setModal(false);
                    dialog.setVisible(true);
                    activeDialog[0] = dialog;
                }
                firedLatch.countDown();
            }
        });

        ReminderScheduler scheduler = new ReminderScheduler(
                scheduleDao, notificationService, 1, LocalDateTime::now, System.err::println
        );
        scheduler.startForUser(1L);

        // 3. Queue the reminder to fire AUTOMATICALLY after TRIGGER_DELAY_SECONDS
        LocalDateTime now = LocalDateTime.now();
        Reminder reminder = new Reminder();
        reminder.setId(101L);
        reminder.setUserId(1L);
        reminder.setTaskName(REMINDER_TITLE);
        reminder.setSubjectName(SUBJECT_NAME);
        reminder.setCategory(TaskCategory.ASSIGNMENT);
        reminder.setPriorityLevel(PRIORITY);
        reminder.setDueDateTime(now.plusMinutes(15));

        ReminderSchedule sched = new ReminderSchedule(
                now.plusSeconds(TRIGGER_DELAY_SECONDS), 15, REMINDER_MESSAGE
        );
        sched.setId(2001L);
        sched.setStatus(ScheduleStatus.PENDING);
        reminder.setSchedules(List.of(sched));

        scheduler.onReminderSaved(reminder);
        System.out.printf("[DEMO] Scheduled '%s' (%s) — firing AUTOMATICALLY in %d seconds...%n",
                REMINDER_TITLE, REMINDER_MESSAGE, TRIGGER_DELAY_SECONDS);

        if (serialManager.isConnected()) {
            serialManager.sendLcdTest(REMINDER_TITLE, "NEXT IN " + TRIGGER_DELAY_SECONDS + " SEC");
        }

        boolean fired = firedLatch.await(TRIGGER_DELAY_SECONDS + 8L, TimeUnit.SECONDS);
        Thread.sleep(2000); // Allow async chime & LCD write to finish

        scheduler.stop();
        serialManager.disconnect();
        System.out.println("[DEMO] Finished. Reminder fired=" + fired);
        if (autoExit) {
            if (activeDialog[0] != null) {
                SwingUtilities.invokeAndWait(() -> activeDialog[0].dispose());
            }
            System.exit(fired ? 0 : 1);
        }
    }

    private static String resolvePort(Esp32SerialManager manager, String configured) {
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        List<Esp32SerialManager.PortInfo> ports = manager.listAvailablePorts();
        return ports.isEmpty() ? "" : ports.get(0).systemPortName();
    }
}

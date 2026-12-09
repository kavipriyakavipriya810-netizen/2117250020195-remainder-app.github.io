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
import com.college.reminder.util.DateTimeUtil;
import com.college.reminder.util.DesktopSoundPlayer;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Interactive standalone Swing window demonstrating AUTOMATIC PriorityQueue reminder
 * alerts (automatic laptop audio chime + 16x2 I2C LCD display for active & due tasks).
 */
public class InteractiveSoundAlertTest extends JFrame {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JTextField taskNameField = new JTextField("Java Assignment", 14);
    private final JComboBox<Integer> delaySecondsCombo = new JComboBox<>(new Integer[]{5, 10, 15, 30});
    private final JComboBox<PriorityLevel> priorityCombo = new JComboBox<>(PriorityLevel.values());
    private final JComboBox<String> portCombo = new JComboBox<>();
    private final JTextArea logArea = new JTextArea(15, 70);
    private final JLabel countdownLabel = new JLabel("Initializing automatic scheduler & ESP32 LCD...");
    private final JLabel lcdStatusLabel = new JLabel("ESP32 LCD: Connecting...");

    private final AtomicInteger manualPressCount = new AtomicInteger(0);
    private final AtomicLong nextReminderSeq = new AtomicLong(1);
    private final Set<Long> triggeredScheduleIds = ConcurrentHashMap.newKeySet();

    private final Esp32SerialManager serialManager;
    private final NotificationService notificationService;
    private final ReminderScheduler scheduler;
    private final Timer countdownTimer;

    public InteractiveSoundAlertTest() {
        super("Smart College Reminder — Automatic Audio & 16x2 I2C LCD Test");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(920, 560));

        this.serialManager = new Esp32SerialManager();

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
                s.setDesktopNotificationsEnabled(true);
                s.setBuzzerEnabled(false); // Skip physical buzzer; display on 16x2 I2C LCD + laptop sound
                return s;
            }
        };

        this.notificationService = new NotificationService(historyDao, settingsService, serialManager);
        this.scheduler = new ReminderScheduler(
                scheduleDao, notificationService, 1, LocalDateTime::now, err -> appendLog("[ERROR] " + err)
        );

        serialManager.addListener(new HardwareStatusListener() {
            @Override
            public void onConnectionChanged(boolean connected, String portName, String statusMessage) {
                SwingUtilities.invokeLater(() -> {
                    if (connected) {
                        lcdStatusLabel.setText("ESP32 LCD: Connected (" + portName + ")");
                        lcdStatusLabel.setForeground(new Color(22, 163, 74));
                        appendLog("[ESP32] Connected on " + portName);
                        syncActiveTaskToLcdAsync();
                    } else {
                        lcdStatusLabel.setText("ESP32 LCD: " + statusMessage);
                        lcdStatusLabel.setForeground(new Color(220, 38, 38));
                    }
                });
            }

            @Override
            public void onMessageReceived(SerialProtocol.ParsedResponse response) {
                SwingUtilities.invokeLater(() -> appendLog("[ESP32 RX] " + response.rawLine()));
            }

            @Override
            public void onHardwareError(String errorMessage) {
                SwingUtilities.invokeLater(() -> appendLog("[ESP32 ERR] " + errorMessage));
            }
        });

        notificationService.addListener(new NotificationListener() {
            @Override
            public void onReminderDue(ReminderTask task, NotificationHistory historyEntry, boolean missedAlert) {
                appendLog(String.format(
                        "[AUTO-ALERT FIRED] '%s' (%s) DUE — laptop chime played + LCD updated (hwSent=%s, hwAck=%s)",
                        task.getTaskName(),
                        task.getScheduleLabel(),
                        historyEntry.isHardwareSent(),
                        historyEntry.isHardwareAck()
                ));
                JOptionPane pane = new JOptionPane(
                        "Automatic Reminder Due!\n\nTask: " + task.getTaskName()
                                + "\nSubject: " + task.getSubjectName()
                                + "\nAlert: " + task.getScheduleLabel()
                                + "\nDue: " + DateTimeUtil.formatDueTime12h(task.getDueDateTime())
                                + "\n16x2 LCD Sent: " + (historyEntry.isHardwareAck() ? "YES (ACK)" : (historyEntry.isHardwareSent() ? "SENT" : "NOT CONNECTED")),
                        JOptionPane.INFORMATION_MESSAGE
                );
                javax.swing.JDialog dialog = pane.createDialog(InteractiveSoundAlertTest.this, "Automatic Reminder Alert");
                dialog.setModal(false);
                dialog.setAlwaysOnTop(true);
                dialog.setVisible(true);
            }
        });

        initUi();
        pack();
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                scheduler.stop();
                serialManager.disconnect();
                System.exit(0);
            }
        });

        // Start real background ScheduledExecutorService polling every 1 second
        scheduler.startForUser(1L);

        // Schedule two upcoming reminders so active task appears on LCD, then due alerts trigger automatically
        scheduleAutoReminder("Java Assignment", 5, PriorityLevel.HIGH);
        scheduleAutoReminder("Exam Alert", 12, PriorityLevel.CRITICAL);

        // Auto-connect to available COM port (preferring COM4 if present)
        refreshPortsAndAutoConnect();

        countdownTimer = new Timer(500, e -> updateCountdownStatus());
        countdownTimer.start();
    }

    private void initUi() {
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel topPanel = new JPanel(new BorderLayout(0, 6));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        priorityCombo.setSelectedItem(PriorityLevel.HIGH);

        JButton scheduleBtn = new JButton("Schedule Auto-Reminder");
        scheduleBtn.setBackground(new Color(22, 163, 74));
        scheduleBtn.setForeground(Color.WHITE);
        scheduleBtn.setFont(new Font("Segoe UI", Font.BOLD, 13));
        scheduleBtn.addActionListener(e -> {
            String name = taskNameField.getText().trim();
            if (name.isEmpty()) {
                name = "Scheduled Task";
            }
            int secs = (Integer) delaySecondsCombo.getSelectedItem();
            PriorityLevel prio = (PriorityLevel) priorityCombo.getSelectedItem();
            scheduleAutoReminder(name, secs, prio);
        });

        JButton manualTestBtn = new JButton("Manual Sound Test");
        manualTestBtn.addActionListener(e -> onManualSoundTest());

        JButton clearLogBtn = new JButton("Clear Log");
        clearLogBtn.addActionListener(e -> logArea.setText(""));

        controls.add(new JLabel("Task:"));
        controls.add(taskNameField);
        controls.add(new JLabel("In (sec):"));
        controls.add(delaySecondsCombo);
        controls.add(new JLabel("Priority:"));
        controls.add(priorityCombo);
        controls.add(scheduleBtn);
        controls.add(manualTestBtn);
        controls.add(clearLogBtn);

        JPanel hwBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        portCombo.setEditable(true);
        JButton connectBtn = new JButton("Connect LCD");
        connectBtn.addActionListener(e -> connectSelectedPort());
        JButton testLcdBtn = new JButton("Test 16x2 LCD");
        testLcdBtn.addActionListener(e -> new Thread(() -> {
            boolean ok = serialManager.sendLcdTest("SMART REMINDER", "I2C LCD READY!");
            SwingUtilities.invokeLater(() -> appendLog("[MANUAL LCD TEST] ack=" + ok));
        }, "manual-lcd-test").start());
        JButton clearLcdBtn = new JButton("Clear LCD");
        clearLcdBtn.addActionListener(e -> new Thread(() -> serialManager.clearDisplayAndBuzzer(), "clear-lcd").start());
        lcdStatusLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));

        hwBar.add(new JLabel("ESP32 Port:"));
        hwBar.add(portCombo);
        hwBar.add(connectBtn);
        hwBar.add(testLcdBtn);
        hwBar.add(clearLcdBtn);
        hwBar.add(lcdStatusLabel);

        topPanel.add(controls, BorderLayout.NORTH);
        topPanel.add(hwBar, BorderLayout.SOUTH);

        logArea.setEditable(false);
        logArea.setFont(new Font("Consolas", Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(logArea);

        countdownLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        countdownLabel.setForeground(new Color(37, 99, 235));

        root.add(topPanel, BorderLayout.NORTH);
        root.add(scroll, BorderLayout.CENTER);
        root.add(countdownLabel, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void refreshPortsAndAutoConnect() {
        List<Esp32SerialManager.PortInfo> ports = serialManager.listAvailablePorts();
        portCombo.removeAllItems();
        String preferred = null;
        for (Esp32SerialManager.PortInfo p : ports) {
            portCombo.addItem(p.systemPortName());
            if ("COM4".equalsIgnoreCase(p.systemPortName()) || preferred == null) {
                preferred = p.systemPortName();
            }
        }
        if (preferred != null) {
            portCombo.setSelectedItem(preferred);
            connectSelectedPort();
        } else {
            lcdStatusLabel.setText("ESP32 LCD: No COM port detected");
        }
    }

    private void connectSelectedPort() {
        Object item = portCombo.getSelectedItem();
        if (item == null || item.toString().isBlank()) {
            return;
        }
        String portName = item.toString().trim();
        new Thread(() -> {
            if (serialManager.connect(portName, 115200)) {
                serialManager.requestStatus();
            }
        }, "esp32-connect-ui").start();
    }

    private void scheduleAutoReminder(String taskName, int delaySeconds, PriorityLevel prio) {
        long seq = nextReminderSeq.getAndIncrement();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime triggerAt = now.plusSeconds(delaySeconds);

        Reminder reminder = new Reminder();
        reminder.setId(9000L + seq);
        reminder.setUserId(1L);
        reminder.setTaskName(taskName);
        reminder.setSubjectName("CS301");
        reminder.setCategory(TaskCategory.ASSIGNMENT);
        reminder.setPriorityLevel(prio);
        reminder.setDueDateTime(triggerAt.plusMinutes(15));

        ReminderSchedule sched = new ReminderSchedule(triggerAt, 15, "Scheduled +" + delaySeconds + "s");
        sched.setId(50000L + seq);
        sched.setStatus(ScheduleStatus.PENDING);
        reminder.setSchedules(List.of(sched));

        scheduler.onReminderSaved(reminder);
        appendLog(String.format(
                "[SCHEDULED #%d] '%s' queued in PriorityQueue — fires AUTOMATICALLY in %ds at %s",
                seq, taskName, delaySeconds, triggerAt.format(TIME_FMT)
        ));
        syncActiveTaskToLcdAsync();
        updateCountdownStatus();
    }

    private void syncActiveTaskToLcdAsync() {
        List<ReminderTask> snapshot = scheduler.getQueueSnapshot();
        ReminderTask next = snapshot.isEmpty() ? null : snapshot.get(0);
        if (next != null) {
            new Thread(() -> notificationService.syncActiveReminderToLcd(next), "lcd-active-sync").start();
        }
    }

    private void onManualSoundTest() {
        int pressNum = manualPressCount.incrementAndGet();
        PriorityLevel prio = (PriorityLevel) priorityCombo.getSelectedItem();
        appendLog(String.format("[MANUAL TEST #%d] Playing system chime (priority=%s)", pressNum, prio));
        DesktopSoundPlayer.playReminderChimeAsync(
                prio,
                "Manual Sound Test #" + pressNum,
                result -> SwingUtilities.invokeLater(() -> appendLog(
                        String.format("[SOUND #%d] played=%s method=%s (%s)",
                                result.triggerId(), result.played(), result.method(), result.detail())
                ))
        );
    }

    private void updateCountdownStatus() {
        List<ReminderTask> queued = scheduler.getQueueSnapshot();
        if (queued.isEmpty()) {
            countdownLabel.setText("PriorityQueue empty — schedule another auto-reminder above.");
            return;
        }
        ReminderTask next = queued.get(0);
        long secs = Math.max(0, Duration.between(LocalDateTime.now(), next.getTriggerDateTime()).getSeconds());
        countdownLabel.setText(String.format(
                "PriorityQueue (%d queued) — Next automatic alert: '%s' in %d sec",
                queued.size(), next.getTaskName(), secs
        ));
    }

    private void appendLog(String line) {
        String stamped = "[" + LocalTime.now().format(TIME_FMT) + "] " + line;
        System.out.println(stamped);
        logArea.append(stamped + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(new FlatLightLaf());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> new InteractiveSoundAlertTest().setVisible(true));
    }
}

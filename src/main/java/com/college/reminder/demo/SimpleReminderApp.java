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
import com.college.reminder.model.TaskStatus;
import com.college.reminder.scheduler.ReminderScheduler;
import com.college.reminder.service.NotificationListener;
import com.college.reminder.service.NotificationService;
import com.college.reminder.service.SettingsService;
import com.college.reminder.util.DateTimeUtil;
import com.college.reminder.util.DesktopSoundPlayer;
import com.college.reminder.view.ThemePalette;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Simple, standalone Swing application for adding and editing Date, Time, Events,
 * Assignments, and Projects with automatic laptop sound alerts and 16x2 I2C LCD display
 * (ESP32 SDA=GPIO21, SCL=GPIO22, 0x27) — no MySQL setup required.
 */
public class SimpleReminderApp extends JFrame implements NotificationListener, HardwareStatusListener {

    private static final DateTimeFormatter DATE_INPUT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_INPUT_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final SimpleReminderStore store;
    private final Esp32SerialManager serialManager;
    private final NotificationService notificationService;
    private final ReminderScheduler scheduler;

    // Form fields
    private final JLabel formModeLabel = new JLabel("Add New Reminder");
    private final JTextField titleField = new JTextField(20);
    private final JComboBox<TaskCategory> categoryCombo = new JComboBox<>(TaskCategory.values());
    private final JTextField subjectField = new JTextField(20);
    private final JTextField dateField = new JTextField(11);
    private final JTextField timeField = new JTextField(10);
    private final JComboBox<PriorityLevel> priorityCombo = new JComboBox<>(PriorityLevel.values());

    private final JCheckBox chkAtTime = new JCheckBox("At exact Date & Time", true);
    private final JCheckBox chk15Min = new JCheckBox("15 min before", false);
    private final JCheckBox chk30Min = new JCheckBox("30 min before", false);
    private final JCheckBox chk60Min = new JCheckBox("1 hour before", false);

    private final JButton saveBtn = new JButton("Save Reminder");
    private final JButton clearBtn = new JButton("New / Clear");

    // Table & selection
    private final DefaultTableModel tableModel;
    private final JTable reminderTable;
    private List<Reminder> currentList = new ArrayList<>();
    private Long editingReminderId = null;

    // Hardware & live status
    private final JComboBox<String> portCombo = new JComboBox<>();
    private final JLabel lcdStatusLabel = new JLabel("ESP32 LCD: Connecting...");
    private final JLabel queueStatusLabel = new JLabel("Next alert: None");
    private final Timer countdownTimer;

    public SimpleReminderApp() {
        super("Smart College Reminder — Add/Edit Events, Assignments & Projects (Audio + 16x2 LCD)");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1040, 680));

        this.store = new SimpleReminderStore();
        this.serialManager = new Esp32SerialManager();

        ReminderScheduleDao scheduleDao = new ReminderScheduleDao(null) {
            @Override
            public List<ReminderTask> findActiveQueueTasksForUser(long userId) {
                return store.getActiveQueueTasks();
            }

            @Override
            public boolean markTriggeredAtomically(long scheduleId, LocalDateTime triggeredAt) {
                return store.markScheduleTriggeredAtomically(scheduleId, triggeredAt);
            }

            @Override
            public void updateScheduleStatus(long scheduleId, ScheduleStatus status) {
                store.updateScheduleStatus(scheduleId, status);
            }

            @Override
            public void snoozeSchedule(long scheduleId, LocalDateTime snoozeUntil) {
                store.snoozeSchedule(scheduleId, snoozeUntil);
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
                s.setBuzzerEnabled(false);              // Physical buzzer OFF (LCD + laptop sound)
                return s;
            }
        };

        this.notificationService = new NotificationService(historyDao, settingsService, serialManager);
        this.notificationService.addListener(this);
        this.serialManager.addListener(this);

        this.scheduler = new ReminderScheduler(
                scheduleDao,
                notificationService,
                1,
                LocalDateTime::now,
                err -> SwingUtilities.invokeLater(() -> queueStatusLabel.setText("Scheduler error: " + err))
        );

        this.tableModel = new DefaultTableModel(
                new Object[]{"ID", "Title", "Category", "Subject", "Date & Time", "Priority", "Status"},
                0
        ) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        this.reminderTable = new JTable(tableModel);

        initUi();
        resetForm();
        refreshTable();
        pack();
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                if (countdownTimer != null) {
                    countdownTimer.stop();
                }
                scheduler.stop();
                serialManager.disconnect();
                System.exit(0);
            }
        });

        // Start PriorityQueue background scheduler (1-second polling)
        scheduler.startForUser(1L);

        // Auto-connect to COM4 (or first detected ESP32 port)
        refreshPortsAndConnect();

        countdownTimer = new Timer(1000, e -> updateCountdownLabel());
        countdownTimer.start();
        updateCountdownLabel();
    }

    private void initUi() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(ThemePalette.BG_APP);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        // Header + ESP32 LCD toolbar
        JPanel topBar = new JPanel(new BorderLayout(10, 8));
        topBar.setBackground(ThemePalette.BG_SIDEBAR);
        topBar.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));
        JLabel appTitle = new JLabel("Smart College Reminder Manager");
        appTitle.setFont(ThemePalette.FONT_TITLE);
        appTitle.setForeground(Color.WHITE);
        JLabel sub = new JLabel("Add & Edit Date, Time, Events, Assignments, and Projects — Auto Laptop Sound + 16x2 I2C LCD (0x27)");
        sub.setFont(ThemePalette.FONT_SMALL);
        sub.setForeground(new Color(185, 202, 232));
        titleBox.add(appTitle);
        titleBox.add(sub);

        JPanel hwControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        hwControls.setOpaque(false);
        portCombo.setEditable(true);
        portCombo.setPreferredSize(new Dimension(90, 28));

        JButton connectBtn = new JButton("Connect LCD");
        connectBtn.addActionListener(e -> connectSelectedPort());
        JButton testLcdBtn = new JButton("Test LCD");
        testLcdBtn.addActionListener(e -> new Thread(() -> serialManager.runLcdContrastTest(), "test-lcd").start());
        JButton testSoundBtn = new JButton("Test Sound");
        testSoundBtn.addActionListener(e -> DesktopSoundPlayer.playReminderChimeAsync(PriorityLevel.HIGH, "Manual Test"));

        lcdStatusLabel.setForeground(Color.WHITE);
        lcdStatusLabel.setFont(ThemePalette.FONT_BODY_BOLD);

        hwControls.add(lcdStatusLabel);
        hwControls.add(Box.createHorizontalStrut(6));
        hwControls.add(portCombo);
        hwControls.add(connectBtn);
        hwControls.add(testLcdBtn);
        hwControls.add(testSoundBtn);

        topBar.add(titleBox, BorderLayout.WEST);
        topBar.add(hwControls, BorderLayout.EAST);
        root.add(topBar, BorderLayout.NORTH);

        // Left: Add / Edit Form
        JPanel formCard = new JPanel(new GridBagLayout());
        formCard.setBackground(Color.WHITE);
        formCard.setPreferredSize(new Dimension(380, 0));
        formCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 4, 5, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        formModeLabel.setFont(ThemePalette.FONT_SUBTITLE);
        formModeLabel.setForeground(ThemePalette.PRIMARY);
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        formCard.add(formModeLabel, gbc);

        addFormRow(formCard, gbc, 1, "Title *:", titleField);
        addFormRow(formCard, gbc, 2, "Category *:", categoryCombo);
        addFormRow(formCard, gbc, 3, "Subject / Info:", subjectField);
        addFormRow(formCard, gbc, 4, "Date (YYYY-MM-DD):", dateField);
        addFormRow(formCard, gbc, 5, "Time (HH:mm or HH:mm:ss):", timeField);

        // Quick date/time preset buttons
        JPanel presets = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        presets.setOpaque(false);
        JButton todayBtn = new JButton("Today");
        todayBtn.addActionListener(e -> dateField.setText(LocalDate.now().format(DATE_INPUT_FMT)));
        JButton tomorrowBtn = new JButton("Tomorrow");
        tomorrowBtn.addActionListener(e -> dateField.setText(LocalDate.now().plusDays(1).format(DATE_INPUT_FMT)));
        JButton plus10sBtn = new JButton("+10s Test");
        plus10sBtn.addActionListener(e -> {
            LocalDateTime t = LocalDateTime.now().plusSeconds(10);
            dateField.setText(t.toLocalDate().format(DATE_INPUT_FMT));
            timeField.setText(t.toLocalTime().format(TIME_INPUT_FMT));
            chkAtTime.setSelected(true);
        });
        JButton plus1mBtn = new JButton("+1 min");
        plus1mBtn.addActionListener(e -> {
            LocalDateTime t = LocalDateTime.now().plusMinutes(1);
            dateField.setText(t.toLocalDate().format(DATE_INPUT_FMT));
            timeField.setText(t.toLocalTime().format(TIME_INPUT_FMT));
            chkAtTime.setSelected(true);
        });
        presets.add(todayBtn);
        presets.add(tomorrowBtn);
        presets.add(plus10sBtn);
        presets.add(plus1mBtn);

        gbc.gridx = 0;
        gbc.gridy = 6;
        gbc.gridwidth = 2;
        formCard.add(presets, gbc);

        addFormRow(formCard, gbc, 7, "Priority:", priorityCombo);

        JPanel alertPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        alertPanel.setOpaque(false);
        alertPanel.setBorder(BorderFactory.createTitledBorder("When to Alert"));
        alertPanel.add(chkAtTime);
        alertPanel.add(chk15Min);
        alertPanel.add(chk30Min);
        alertPanel.add(chk60Min);
        gbc.gridx = 0;
        gbc.gridy = 8;
        gbc.gridwidth = 2;
        formCard.add(alertPanel, gbc);

        JPanel formButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        formButtons.setOpaque(false);
        clearBtn.addActionListener(e -> resetForm());
        saveBtn.setBackground(ThemePalette.PRIMARY);
        saveBtn.setForeground(Color.WHITE);
        saveBtn.setFont(ThemePalette.FONT_BODY_BOLD);
        saveBtn.addActionListener(e -> saveOrUpdateReminder());
        formButtons.add(clearBtn);
        formButtons.add(saveBtn);

        gbc.gridy = 9;
        formCard.add(formButtons, gbc);

        // Push form items to top
        gbc.gridy = 10;
        gbc.weighty = 1.0;
        formCard.add(Box.createVerticalGlue(), gbc);

        root.add(formCard, BorderLayout.WEST);

        // Center: Table of Reminders + Row Actions
        JPanel tableCard = new JPanel(new BorderLayout(8, 8));
        tableCard.setBackground(Color.WHITE);
        tableCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)
        ));

        JLabel tableHeader = new JLabel("Scheduled Reminders (Click any row to Edit Date, Time, Event, Assignment, or Project)");
        tableHeader.setFont(ThemePalette.FONT_SUBTITLE);
        tableCard.add(tableHeader, BorderLayout.NORTH);

        reminderTable.setRowHeight(28);
        reminderTable.setFont(ThemePalette.FONT_BODY);
        reminderTable.getTableHeader().setFont(ThemePalette.FONT_BODY_BOLD);
        reminderTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        reminderTable.getColumnModel().getColumn(0).setMaxWidth(45);
        reminderTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelectedRowIntoForm();
            }
        });

        tableCard.add(new JScrollPane(reminderTable), BorderLayout.CENTER);

        JPanel rowActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        rowActions.setOpaque(false);
        JButton completeBtn = new JButton("Mark Completed");
        completeBtn.setBackground(ThemePalette.SUCCESS);
        completeBtn.setForeground(Color.WHITE);
        completeBtn.addActionListener(e -> markSelectedCompleted());

        JButton deleteBtn = new JButton("Delete Selected");
        deleteBtn.setBackground(ThemePalette.DANGER);
        deleteBtn.setForeground(Color.WHITE);
        deleteBtn.addActionListener(e -> deleteSelected());

        rowActions.add(completeBtn);
        rowActions.add(deleteBtn);
        tableCard.add(rowActions, BorderLayout.SOUTH);

        root.add(tableCard, BorderLayout.CENTER);

        // Bottom live PriorityQueue countdown status
        queueStatusLabel.setFont(ThemePalette.FONT_BODY_BOLD);
        queueStatusLabel.setForeground(ThemePalette.PRIMARY);
        root.add(queueStatusLabel, BorderLayout.SOUTH);

        setContentPane(root);
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, java.awt.Component field) {
        gbc.gridwidth = 1;
        gbc.weighty = 0.0;
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0.0;
        JLabel lbl = new JLabel(label);
        lbl.setFont(ThemePalette.FONT_BODY_BOLD);
        panel.add(lbl, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(field, gbc);
    }

    private void resetForm() {
        editingReminderId = null;
        formModeLabel.setText("Add New Reminder");
        saveBtn.setText("Save Reminder");
        titleField.setText("");
        subjectField.setText("");
        categoryCombo.setSelectedItem(TaskCategory.ASSIGNMENT);
        priorityCombo.setSelectedItem(PriorityLevel.HIGH);
        LocalDateTime defaultDue = LocalDateTime.now().plusMinutes(5).withSecond(0).withNano(0);
        dateField.setText(defaultDue.toLocalDate().format(DATE_INPUT_FMT));
        timeField.setText(defaultDue.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")));
        chkAtTime.setSelected(true);
        chk15Min.setSelected(false);
        chk30Min.setSelected(false);
        chk60Min.setSelected(false);
        reminderTable.clearSelection();
    }

    private void loadSelectedRowIntoForm() {
        int row = reminderTable.getSelectedRow();
        if (row < 0 || row >= currentList.size()) {
            return;
        }
        Reminder r = currentList.get(row);
        editingReminderId = r.getId();
        formModeLabel.setText("Editing Reminder #" + r.getId());
        saveBtn.setText("Update Reminder");
        titleField.setText(r.getTaskName());
        categoryCombo.setSelectedItem(r.getCategory());
        subjectField.setText(r.getSubjectName());
        dateField.setText(r.getDueDateTime().toLocalDate().format(DATE_INPUT_FMT));
        timeField.setText(r.getDueDateTime().toLocalTime().format(
                r.getDueDateTime().getSecond() != 0 ? TIME_INPUT_FMT : DateTimeFormatter.ofPattern("HH:mm")
        ));
        priorityCombo.setSelectedItem(r.getPriorityLevel());

        chkAtTime.setSelected(false);
        chk15Min.setSelected(false);
        chk30Min.setSelected(false);
        chk60Min.setSelected(false);
        for (ReminderSchedule s : r.getSchedules()) {
            if (s.getOffsetMinutes() == 0) chkAtTime.setSelected(true);
            else if (s.getOffsetMinutes() == 15) chk15Min.setSelected(true);
            else if (s.getOffsetMinutes() == 30) chk30Min.setSelected(true);
            else if (s.getOffsetMinutes() == 60) chk60Min.setSelected(true);
        }
        if (!chkAtTime.isSelected() && !chk15Min.isSelected() && !chk30Min.isSelected() && !chk60Min.isSelected()) {
            chkAtTime.setSelected(true);
        }
    }

    private void saveOrUpdateReminder() {
        try {
            String title = titleField.getText().trim();
            if (title.isEmpty()) {
                throw new IllegalArgumentException("Please enter a Reminder Title.");
            }
            String subject = subjectField.getText().trim();
            if (subject.isEmpty()) {
                subject = ((TaskCategory) categoryCombo.getSelectedItem()).getDisplayName();
            }

            LocalDate date = DateTimeUtil.parseDate(dateField.getText());
            LocalTime time = parseFlexibleTime(timeField.getText());
            LocalDateTime due = LocalDateTime.of(date, time);

            List<Integer> offsets = new ArrayList<>();
            if (chkAtTime.isSelected()) offsets.add(0);
            if (chk15Min.isSelected()) offsets.add(15);
            if (chk30Min.isSelected()) offsets.add(30);
            if (chk60Min.isSelected()) offsets.add(60);
            if (offsets.isEmpty()) {
                offsets.add(0);
            }

            Reminder reminder = new Reminder();
            if (editingReminderId != null) {
                reminder.setId(editingReminderId);
            }
            reminder.setUserId(1L);
            reminder.setTaskName(title);
            reminder.setSubjectName(subject);
            reminder.setCategory((TaskCategory) categoryCombo.getSelectedItem());
            reminder.setPriorityLevel((PriorityLevel) priorityCombo.getSelectedItem());
            reminder.setDueDateTime(due);
            reminder.setStatus(due.isBefore(LocalDateTime.now()) ? TaskStatus.OVERDUE : TaskStatus.PENDING);

            List<ReminderSchedule> schedules = new ArrayList<>();
            for (Integer offset : offsets) {
                String label = offset == 0 ? "At due time" : offset + " min before";
                ReminderSchedule s = new ReminderSchedule(due.minusMinutes(offset), offset, label);
                s.setStatus(ScheduleStatus.PENDING);
                schedules.add(s);
            }
            reminder.setSchedules(schedules);

            Reminder saved = store.save(reminder);
            scheduler.onReminderSaved(saved);
            syncNextActiveToLcdAsync();
            refreshTable();
            updateCountdownLabel();
            resetForm();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation Error", JOptionPane.WARNING_MESSAGE);
        }
    }

    private LocalTime parseFlexibleTime(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Please enter a valid Time (e.g., 14:30, 14:30:15, or 02:30 PM).");
        }
        String trimmed = raw.trim();
        try {
            return LocalTime.parse(trimmed, TIME_INPUT_FMT);
        } catch (Exception ignored) {
        }
        return DateTimeUtil.parseTime(trimmed);
    }

    private void markSelectedCompleted() {
        int row = reminderTable.getSelectedRow();
        if (row < 0 || row >= currentList.size()) {
            return;
        }
        Reminder r = currentList.get(row);
        store.markCompleted(r.getId());
        scheduler.onReminderRemovedOrCompleted(r.getId());
        syncNextActiveToLcdAsync();
        refreshTable();
        updateCountdownLabel();
        resetForm();
    }

    private void deleteSelected() {
        int row = reminderTable.getSelectedRow();
        if (row < 0 || row >= currentList.size()) {
            return;
        }
        Reminder r = currentList.get(row);
        store.delete(r.getId());
        scheduler.onReminderRemovedOrCompleted(r.getId());
        syncNextActiveToLcdAsync();
        refreshTable();
        updateCountdownLabel();
        resetForm();
    }

    private void refreshTable() {
        currentList = store.getAllRemindersSorted();
        tableModel.setRowCount(0);
        for (Reminder r : currentList) {
            tableModel.addRow(new Object[]{
                    r.getId(),
                    r.getTaskName(),
                    r.getCategory().getDisplayName(),
                    r.getSubjectName(),
                    DateTimeUtil.formatDisplay(r.getDueDateTime()),
                    r.getPriorityLevel().getDisplayName(),
                    r.getStatus().getDisplayName()
            });
        }
    }

    private void refreshPortsAndConnect() {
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
            lcdStatusLabel.setText("ESP32 LCD: No COM port");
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
                serialManager.scanI2cBus();
                serialManager.requestStatus();
                syncNextActiveToLcdAsync();
            }
        }, "esp32-app-connect").start();
    }

    private void syncNextActiveToLcdAsync() {
        List<ReminderTask> snapshot = scheduler.getQueueSnapshot();
        ReminderTask next = snapshot.isEmpty() ? null : snapshot.get(0);
        Thread t = new Thread(() -> notificationService.syncActiveReminderToLcd(next), "lcd-sync");
        t.setDaemon(true);
        t.start();
    }

    private void updateCountdownLabel() {
        List<ReminderTask> queued = scheduler.getQueueSnapshot();
        if (queued.isEmpty()) {
            queueStatusLabel.setText("PriorityQueue empty — add a reminder on the left to schedule automatic sound + 16x2 LCD alerts.");
            return;
        }
        ReminderTask next = queued.get(0);
        long secs = Math.max(0, Duration.between(LocalDateTime.now(), next.getTriggerDateTime()).getSeconds());
        queueStatusLabel.setText(String.format(
                "PriorityQueue (%d active) — Next: '%s' [%s] fires in %ds (at %s)",
                queued.size(),
                next.getTaskName(),
                next.getCategory().getDisplayName(),
                secs,
                DateTimeUtil.formatDueTime12h(next.getTriggerDateTime())
        ));
    }

    @Override
    public void onReminderDue(ReminderTask task, NotificationHistory historyEntry, boolean missedAlert) {
        refreshTable();
        updateCountdownLabel();

        JOptionPane pane = new JOptionPane(
                "Reminder Due Now!\n\nTitle: " + task.getTaskName()
                        + "\nCategory: " + task.getCategory().getDisplayName()
                        + "\nSubject: " + task.getSubjectName()
                        + "\nDue: " + DateTimeUtil.formatDisplay(task.getDueDateTime())
                        + "\n16x2 LCD Updated: " + (historyEntry.isHardwareAck() ? "YES (0x27)" : (historyEntry.isHardwareSent() ? "SENT" : "NOT CONNECTED")),
                JOptionPane.INFORMATION_MESSAGE
        );
        JDialog dialog = pane.createDialog(this, "College Reminder Alert");
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setAlwaysOnTop(true);
        dialog.setModal(false);
        dialog.setVisible(true);
    }

    @Override
    public void onRemindersChanged() {
        refreshTable();
    }

    @Override
    public void onConnectionChanged(boolean connected, String portName, String statusMessage) {
        SwingUtilities.invokeLater(() -> {
            if (connected) {
                lcdStatusLabel.setText("ESP32 LCD: Connected (" + portName + ")");
                lcdStatusLabel.setForeground(new Color(134, 239, 172));
            } else {
                lcdStatusLabel.setText("ESP32 LCD: " + statusMessage);
                lcdStatusLabel.setForeground(new Color(252, 165, 165));
            }
        });
    }

    @Override
    public void onMessageReceived(SerialProtocol.ParsedResponse response) {
        System.out.println("[ESP32 RX] " + response.rawLine());
    }

    @Override
    public void onHardwareError(String errorMessage) {
        System.err.println("[ESP32 ERR] " + errorMessage);
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(new FlatLightLaf());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> {
            SimpleReminderApp app = new SimpleReminderApp();
            app.setState(JFrame.NORMAL);
            app.setAlwaysOnTop(true);
            app.setVisible(true);
            app.toFront();
            app.requestFocus();
            Timer releaseTop = new Timer(1200, e -> app.setAlwaysOnTop(false));
            releaseTop.setRepeats(false);
            releaseTop.start();
        });
    }
}

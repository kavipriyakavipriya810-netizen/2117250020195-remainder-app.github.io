package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.hardware.HardwareStatusListener;
import com.college.reminder.hardware.SerialProtocol;
import com.college.reminder.model.NotificationHistory;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.User;
import com.college.reminder.service.NotificationListener;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Primary desktop frame hosting sidebar navigation, CardLayout screens,
 * live status bar, and real-time notification/hardware listeners.
 */
public class MainFrame extends JFrame implements NotificationListener, HardwareStatusListener {

    private static final String CARD_DASHBOARD = "DASHBOARD";
    private static final String CARD_ADD = "ADD";
    private static final String CARD_MANAGE = "MANAGE";
    private static final String CARD_CALENDAR = "CALENDAR";
    private static final String CARD_SETTINGS = "SETTINGS";

    private final AppController controller;
    private final User currentUser;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentCards = new JPanel(cardLayout);
    private final Map<String, JButton> navButtons = new LinkedHashMap<>();

    private final DashboardPanel dashboardPanel;
    private final AddReminderPanel addReminderPanel;
    private final ManageRemindersPanel manageRemindersPanel;
    private final CalendarPanel calendarPanel;
    private final SettingsPanel settingsPanel;

    private final JLabel statusMessageLabel = new JLabel("Ready");
    private final JLabel hardwareBadgeLabel = new JLabel("ESP32: Disconnected");
    private final JLabel clockLabel = new JLabel();
    private final Timer clockTimer;

    public MainFrame(AppController controller, User currentUser) {
        this.controller = controller;
        this.currentUser = currentUser;

        this.dashboardPanel = new DashboardPanel(controller, currentUser, () -> showScreen(CARD_ADD));
        this.addReminderPanel = new AddReminderPanel(controller, currentUser, () -> {
            refreshAllScreens();
            showScreen(CARD_MANAGE);
        });
        this.manageRemindersPanel = new ManageRemindersPanel(controller, currentUser, reminder -> {
            addReminderPanel.loadReminderForEdit(reminder);
            showScreen(CARD_ADD);
        });
        this.calendarPanel = new CalendarPanel(controller, currentUser);
        this.settingsPanel = new SettingsPanel(controller, currentUser);

        setTitle("Smart College Reminder System — " + currentUser.getFullName());
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1120, 720));
        setPreferredSize(new Dimension(1240, 780));

        initUi();
        pack();
        setLocationRelativeTo(null);

        controller.getNotificationService().addListener(this);
        controller.getSerialManager().addListener(this);

        clockTimer = new Timer(1000, e -> updateClock());
        clockTimer.start();
        updateClock();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                controller.shutdown();
                dispose();
                System.exit(0);
            }
        });

        refreshAllScreens();
        showScreen(CARD_DASHBOARD);
    }

    private void initUi() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(ThemePalette.BG_APP);

        // Sidebar
        JPanel sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBackground(ThemePalette.BG_SIDEBAR);
        sidebar.setPreferredSize(new Dimension(230, 0));
        sidebar.setBorder(BorderFactory.createEmptyBorder(18, 14, 18, 14));

        JLabel appBrand = new JLabel("College Reminder");
        appBrand.setFont(ThemePalette.FONT_TITLE);
        appBrand.setForeground(Color.WHITE);
        JLabel userTag = new JLabel("Signed in: @" + currentUser.getUsername());
        userTag.setFont(ThemePalette.FONT_SMALL);
        userTag.setForeground(new Color(170, 190, 224));

        sidebar.add(appBrand);
        sidebar.add(Box.createVerticalStrut(4));
        sidebar.add(userTag);
        sidebar.add(Box.createVerticalStrut(24));

        addNavButton(sidebar, CARD_DASHBOARD, "Dashboard");
        addNavButton(sidebar, CARD_ADD, "Add Reminder");
        addNavButton(sidebar, CARD_MANAGE, "Manage Reminders");
        addNavButton(sidebar, CARD_CALENDAR, "Calendar");
        addNavButton(sidebar, CARD_SETTINGS, "Settings");

        sidebar.add(Box.createVerticalGlue());

        JButton logoutBtn = new JButton("Logout");
        logoutBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        logoutBtn.setBackground(new Color(185, 28, 28));
        logoutBtn.setForeground(Color.WHITE);
        logoutBtn.setFont(ThemePalette.FONT_BODY_BOLD);
        logoutBtn.setFocusPainted(false);
        logoutBtn.addActionListener(e -> controller.logout());
        sidebar.add(logoutBtn);

        root.add(sidebar, BorderLayout.WEST);

        // Content area
        contentCards.add(dashboardPanel, CARD_DASHBOARD);
        contentCards.add(addReminderPanel, CARD_ADD);
        contentCards.add(manageRemindersPanel, CARD_MANAGE);
        contentCards.add(calendarPanel, CARD_CALENDAR);
        contentCards.add(settingsPanel, CARD_SETTINGS);
        root.add(contentCards, BorderLayout.CENTER);

        // Bottom status bar
        JPanel statusBar = new JPanel(new BorderLayout(16, 0));
        statusBar.setBackground(Color.WHITE);
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(6, 14, 6, 14)
        ));

        statusMessageLabel.setFont(ThemePalette.FONT_SMALL);
        statusMessageLabel.setForeground(ThemePalette.TEXT_MUTED);

        JPanel rightMeta = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 16, 0));
        rightMeta.setOpaque(false);
        hardwareBadgeLabel.setFont(ThemePalette.FONT_BODY_BOLD);
        hardwareBadgeLabel.setForeground(ThemePalette.DANGER);
        clockLabel.setFont(ThemePalette.FONT_SMALL);
        clockLabel.setForeground(ThemePalette.TEXT_MUTED);

        rightMeta.add(hardwareBadgeLabel);
        rightMeta.add(clockLabel);

        statusBar.add(statusMessageLabel, BorderLayout.CENTER);
        statusBar.add(rightMeta, BorderLayout.EAST);
        root.add(statusBar, BorderLayout.SOUTH);

        setContentPane(root);
    }

    private void addNavButton(JPanel sidebar, String cardKey, String label) {
        JButton btn = new JButton(label);
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        btn.setFont(ThemePalette.FONT_BODY_BOLD);
        btn.setForeground(ThemePalette.TEXT_SIDEBAR);
        btn.setBackground(ThemePalette.BG_SIDEBAR);
        btn.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        btn.setFocusPainted(false);
        btn.addActionListener(e -> {
            if (CARD_ADD.equals(cardKey)) {
                addReminderPanel.resetToNewMode();
            }
            showScreen(cardKey);
        });
        navButtons.put(cardKey, btn);
        sidebar.add(btn);
        sidebar.add(Box.createVerticalStrut(6));
    }

    public void showScreen(String cardKey) {
        cardLayout.show(contentCards, cardKey);
        for (Map.Entry<String, JButton> entry : navButtons.entrySet()) {
            boolean active = entry.getKey().equals(cardKey);
            entry.getValue().setBackground(active ? ThemePalette.BG_SIDEBAR_ACTIVE : ThemePalette.BG_SIDEBAR);
            entry.getValue().setForeground(active ? Color.WHITE : ThemePalette.TEXT_SIDEBAR);
        }
        switch (cardKey) {
            case CARD_DASHBOARD -> dashboardPanel.refreshData();
            case CARD_MANAGE -> manageRemindersPanel.refreshData();
            case CARD_CALENDAR -> calendarPanel.refreshData();
            case CARD_SETTINGS -> settingsPanel.refreshData();
            default -> {
            }
        }
    }

    public void refreshAllScreens() {
        dashboardPanel.refreshData();
        manageRemindersPanel.refreshData();
        calendarPanel.refreshData();
    }

    public void showStatusMessage(String message, boolean isError) {
        statusMessageLabel.setText(message);
        statusMessageLabel.setForeground(isError ? ThemePalette.DANGER : ThemePalette.TEXT_MUTED);
    }

    private void updateClock() {
        clockLabel.setText(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy  hh:mm:ss a")));
    }

    @Override
    public void onReminderDue(ReminderTask task, NotificationHistory historyEntry, boolean missedAlert) {
        refreshAllScreens();
        showStatusMessage("Reminder alert triggered: " + task.getTaskName(), false);
        ReminderNotificationDialog dialog = new ReminderNotificationDialog(this, controller, task, historyEntry, missedAlert);
        dialog.setVisible(true);
    }

    @Override
    public void onRemindersChanged() {
        refreshAllScreens();
    }

    @Override
    public void onConnectionChanged(boolean connected, String portName, String statusMessage) {
        SwingUtilities.invokeLater(() -> {
            if (connected) {
                hardwareBadgeLabel.setText("ESP32: Connected (" + portName + ")");
                hardwareBadgeLabel.setForeground(ThemePalette.SUCCESS);
                controller.getReminderService().syncNextActiveReminderToLcdAsync();
            } else {
                hardwareBadgeLabel.setText("ESP32: Disconnected");
                hardwareBadgeLabel.setForeground(ThemePalette.DANGER);
            }
            settingsPanel.updateConnectionLabel(connected, portName, statusMessage);
            showStatusMessage("Hardware: " + statusMessage, !connected);
        });
    }

    @Override
    public void onMessageReceived(SerialProtocol.ParsedResponse response) {
        SwingUtilities.invokeLater(() ->
                showStatusMessage("ESP32 -> " + response.rawLine(), false)
        );
    }

    @Override
    public void onHardwareError(String errorMessage) {
        SwingUtilities.invokeLater(() -> showStatusMessage(errorMessage, true));
    }

    @Override
    public void dispose() {
        clockTimer.stop();
        controller.getNotificationService().removeListener(this);
        controller.getSerialManager().removeListener(this);
        super.dispose();
    }
}

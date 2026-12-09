package com.college.reminder.controller;

import com.college.reminder.dao.ApplicationSettingsDao;
import com.college.reminder.dao.CompletedTaskDao;
import com.college.reminder.dao.NotificationHistoryDao;
import com.college.reminder.dao.ReminderDao;
import com.college.reminder.dao.ReminderScheduleDao;
import com.college.reminder.dao.UserDao;
import com.college.reminder.database.DatabaseConnectionManager;
import com.college.reminder.database.DatabaseInitializer;
import com.college.reminder.hardware.Esp32SerialManager;
import com.college.reminder.model.ApplicationSettings;
import com.college.reminder.model.User;
import com.college.reminder.scheduler.ReminderScheduler;
import com.college.reminder.service.AuthService;
import com.college.reminder.service.NotificationService;
import com.college.reminder.service.ReminderService;
import com.college.reminder.service.SettingsService;
import com.college.reminder.view.LoginFrame;
import com.college.reminder.view.MainFrame;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Application coordinator connecting services, PriorityQueue scheduler,
 * ESP32 hardware manager, and Java Swing windows.
 */
public class AppController {

    private final DatabaseConnectionManager connectionManager;
    private final DatabaseInitializer databaseInitializer;
    private final Esp32SerialManager serialManager;
    private final AuthService authService;
    private final SettingsService settingsService;
    private final NotificationService notificationService;
    private final ReminderScheduler scheduler;
    private final ReminderService reminderService;

    private LoginFrame loginFrame;
    private MainFrame mainFrame;

    public AppController() {
        this.connectionManager = DatabaseConnectionManager.getInstance();
        this.databaseInitializer = new DatabaseInitializer(connectionManager);
        this.serialManager = new Esp32SerialManager();

        UserDao userDao = new UserDao(connectionManager);
        ReminderDao reminderDao = new ReminderDao(connectionManager);
        ReminderScheduleDao scheduleDao = new ReminderScheduleDao(connectionManager);
        CompletedTaskDao completedTaskDao = new CompletedTaskDao(connectionManager);
        ApplicationSettingsDao settingsDao = new ApplicationSettingsDao(connectionManager);
        NotificationHistoryDao historyDao = new NotificationHistoryDao(connectionManager);

        this.authService = new AuthService(userDao);
        this.settingsService = new SettingsService(settingsDao);
        this.notificationService = new NotificationService(historyDao, settingsService, serialManager);
        this.scheduler = new ReminderScheduler(
                scheduleDao,
                notificationService,
                1,
                err -> SwingUtilities.invokeLater(() -> {
                    if (mainFrame != null) {
                        mainFrame.showStatusMessage(err, true);
                    }
                })
        );
        this.reminderService = new ReminderService(
                reminderDao,
                scheduleDao,
                completedTaskDao,
                scheduler,
                notificationService
        );
    }

    public void start() {
        SwingUtilities.invokeLater(() -> {
            tryInitializeDatabaseSilently();
            showLoginFrame();
        });
    }

    public String testAndInitializeDatabase() {
        String connError = connectionManager.testConnection();
        if (connError != null) {
            // Try initializing DB first in case only database doesn't exist yet
            try {
                databaseInitializer.initializeDatabase();
                return null;
            } catch (Exception ex) {
                return ex.getMessage();
            }
        }
        try {
            databaseInitializer.initializeDatabase();
            return null;
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    private void tryInitializeDatabaseSilently() {
        try {
            databaseInitializer.initializeDatabase();
        } catch (Exception ignored) {
            // Login screen lets user test/configure MySQL if not yet running
        }
    }

    public void showLoginFrame() {
        if (mainFrame != null) {
            mainFrame.dispose();
            mainFrame = null;
        }
        loginFrame = new LoginFrame(this);
        loginFrame.setVisible(true);
    }

    public void onAuthenticated(User user) {
        if (loginFrame != null) {
            loginFrame.dispose();
            loginFrame = null;
        }

        ApplicationSettings settings = settingsService.loadForUser(user.getId());
        mainFrame = new MainFrame(this, user);
        mainFrame.setVisible(true);

        scheduler.startForUser(user.getId());

        if (settings.isAutoConnectHardware() && !settings.getSerialPort().isBlank()) {
            new Thread(() -> serialManager.connect(settings.getSerialPort(), settings.getBaudRate()),
                    "esp32-autoconnect").start();
        }
    }

    public void logout() {
        int confirm = JOptionPane.showConfirmDialog(
                mainFrame,
                "Are you sure you want to log out?",
                "Confirm Logout",
                JOptionPane.YES_NO_OPTION
        );
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        scheduler.stop();
        serialManager.disconnect();
        settingsService.clearCache();
        authService.logout();
        showLoginFrame();
    }

    public void shutdown() {
        scheduler.stop();
        serialManager.disconnect();
    }

    public DatabaseConnectionManager getConnectionManager() {
        return connectionManager;
    }

    public AuthService getAuthService() {
        return authService;
    }

    public SettingsService getSettingsService() {
        return settingsService;
    }

    public NotificationService getNotificationService() {
        return notificationService;
    }

    public ReminderService getReminderService() {
        return reminderService;
    }

    public ReminderScheduler getScheduler() {
        return scheduler;
    }

    public Esp32SerialManager getSerialManager() {
        return serialManager;
    }
}

package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.database.DatabaseException;
import com.college.reminder.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/**
 * Login and student account registration screen with MySQL connection diagnostics.
 */
public class LoginFrame extends JFrame {

    private final AppController controller;

    private final JTextField loginUsernameField = new JTextField(20);
    private final JPasswordField loginPasswordField = new JPasswordField(20);

    private final JTextField regUsernameField = new JTextField(20);
    private final JTextField regFullNameField = new JTextField(20);
    private final JTextField regEmailField = new JTextField(20);
    private final JPasswordField regPasswordField = new JPasswordField(20);
    private final JPasswordField regConfirmField = new JPasswordField(20);

    private final JLabel dbStatusLabel = new JLabel("Checking MySQL status...");

    public LoginFrame(AppController controller) {
        this.controller = controller;
        setTitle("Smart College Reminder System - Sign In");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(520, 480));
        setResizable(false);
        initUi();
        pack();
        setLocationRelativeTo(null);
        refreshDbStatus();
    }

    private void initUi() {
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(ThemePalette.BG_APP);
        root.setBorder(BorderFactory.createEmptyBorder(20, 24, 16, 24));

        // Header banner
        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBackground(ThemePalette.BG_SIDEBAR);
        header.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));

        JLabel title = new JLabel("Smart College Reminder System");
        title.setFont(ThemePalette.FONT_TITLE);
        title.setForeground(Color.WHITE);

        JLabel subtitle = new JLabel("Java Swing + MySQL JDBC + PriorityQueue + ESP32 Hardware");
        subtitle.setFont(ThemePalette.FONT_SMALL);
        subtitle.setForeground(new Color(185, 202, 232));

        header.add(title);
        header.add(Box.createVerticalStrut(4));
        header.add(subtitle);
        root.add(header, BorderLayout.NORTH);

        // Tabs for Login and Register
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(ThemePalette.FONT_BODY_BOLD);
        tabs.addTab("Sign In", buildLoginPanel());
        tabs.addTab("Create Student Account", buildRegisterPanel());
        root.add(tabs, BorderLayout.CENTER);

        // Footer DB status bar
        JPanel footer = new JPanel(new BorderLayout(8, 0));
        footer.setOpaque(false);
        dbStatusLabel.setFont(ThemePalette.FONT_SMALL);
        dbStatusLabel.setHorizontalAlignment(SwingConstants.LEFT);

        JButton dbConfigBtn = new JButton("Configure MySQL");
        dbConfigBtn.addActionListener(e -> {
            new DatabaseConfigDialog(this, controller).setVisible(true);
            refreshDbStatus();
        });

        footer.add(dbStatusLabel, BorderLayout.CENTER);
        footer.add(dbConfigBtn, BorderLayout.EAST);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
    }

    private JPanel buildLoginPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 6, 8, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0;
        gbc.gridy = 0;
        panel.add(new JLabel("Username:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(loginUsernameField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0.0;
        panel.add(new JLabel("Password:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(loginPasswordField, gbc);

        JButton loginBtn = new JButton("Sign In");
        loginBtn.setBackground(ThemePalette.PRIMARY);
        loginBtn.setForeground(Color.WHITE);
        loginBtn.setFont(ThemePalette.FONT_BODY_BOLD);
        loginBtn.addActionListener(e -> handleLogin());

        loginPasswordField.addActionListener(e -> handleLogin());

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        gbc.insets = new Insets(16, 6, 6, 6);
        panel.add(loginBtn, gbc);

        return panel;
    }

    private JPanel buildRegisterPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(14, 24, 14, 24));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 6, 5, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        addFormRow(panel, gbc, 0, "Username:", regUsernameField);
        addFormRow(panel, gbc, 1, "Full Name:", regFullNameField);
        addFormRow(panel, gbc, 2, "Email (optional):", regEmailField);
        addFormRow(panel, gbc, 3, "Password (min 6):", regPasswordField);
        addFormRow(panel, gbc, 4, "Confirm Password:", regConfirmField);

        JButton registerBtn = new JButton("Create Account & Sign In");
        registerBtn.setBackground(ThemePalette.SUCCESS);
        registerBtn.setForeground(Color.WHITE);
        registerBtn.setFont(ThemePalette.FONT_BODY_BOLD);
        registerBtn.addActionListener(e -> handleRegister());

        gbc.gridx = 0;
        gbc.gridy = 5;
        gbc.gridwidth = 2;
        gbc.insets = new Insets(12, 6, 4, 6);
        panel.add(registerBtn, gbc);

        return panel;
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, java.awt.Component comp) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0.0;
        panel.add(new JLabel(label), gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(comp, gbc);
    }

    private void refreshDbStatus() {
        String err = controller.getConnectionManager().testConnection();
        if (err == null) {
            dbStatusLabel.setText("MySQL: Connected (college_reminder_db)");
            dbStatusLabel.setForeground(ThemePalette.SUCCESS);
        } else {
            dbStatusLabel.setText("MySQL: Not Connected - click Configure MySQL");
            dbStatusLabel.setForeground(ThemePalette.DANGER);
        }
    }

    private void handleLogin() {
        try {
            String initErr = controller.testAndInitializeDatabase();
            if (initErr != null) {
                JOptionPane.showMessageDialog(this, initErr, "Database Connection Error", JOptionPane.ERROR_MESSAGE);
                refreshDbStatus();
                return;
            }
            User user = controller.getAuthService().login(
                    loginUsernameField.getText(),
                    new String(loginPasswordField.getPassword())
            );
            controller.onAuthenticated(user);
        } catch (IllegalArgumentException | DatabaseException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Login Failed", JOptionPane.ERROR_MESSAGE);
            refreshDbStatus();
        }
    }

    private void handleRegister() {
        String pass = new String(regPasswordField.getPassword());
        String confirm = new String(regConfirmField.getPassword());
        if (!pass.equals(confirm)) {
            JOptionPane.showMessageDialog(this, "Passwords do not match.", "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            String initErr = controller.testAndInitializeDatabase();
            if (initErr != null) {
                JOptionPane.showMessageDialog(this, initErr, "Database Connection Error", JOptionPane.ERROR_MESSAGE);
                refreshDbStatus();
                return;
            }
            User created = controller.getAuthService().register(
                    regUsernameField.getText(),
                    regFullNameField.getText(),
                    regEmailField.getText(),
                    pass
            );
            JOptionPane.showMessageDialog(
                    this,
                    "Account created for " + created.getFullName() + "!",
                    "Welcome",
                    JOptionPane.INFORMATION_MESSAGE
            );
            controller.onAuthenticated(created);
        } catch (IllegalArgumentException | DatabaseException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Registration Error", JOptionPane.ERROR_MESSAGE);
            refreshDbStatus();
        }
    }
}

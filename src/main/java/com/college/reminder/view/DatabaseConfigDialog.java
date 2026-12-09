package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.database.DatabaseConfig;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/**
 * Modal dialog allowing users to configure and test MySQL JDBC credentials
 * and automatically initialize the college_reminder_db schema.
 */
public class DatabaseConfigDialog extends JDialog {

    private final AppController controller;
    private final JTextField hostField;
    private final JTextField portField;
    private final JTextField dbNameField;
    private final JTextField userField;
    private final JPasswordField passwordField;

    public DatabaseConfigDialog(Frame owner, AppController controller) {
        super(owner, "MySQL Database Configuration", true);
        this.controller = controller;

        DatabaseConfig config = controller.getConnectionManager().getConfig();
        hostField = new JTextField(config.getHost(), 20);
        portField = new JTextField(String.valueOf(config.getPort()), 8);
        dbNameField = new JTextField(config.getDatabaseName(), 20);
        userField = new JTextField(config.getUsername(), 20);
        passwordField = new JPasswordField(config.getPassword(), 20);

        initUi();
        pack();
        setLocationRelativeTo(owner);
    }

    private void initUi() {
        setLayout(new BorderLayout(10, 10));
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(16, 18, 8, 18));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        addRow(form, gbc, 0, "MySQL Host:", hostField);
        addRow(form, gbc, 1, "Port:", portField);
        addRow(form, gbc, 2, "Database Name:", dbNameField);
        addRow(form, gbc, 3, "Username:", userField);
        addRow(form, gbc, 4, "Password:", passwordField);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
        JButton testBtn = new JButton("Test & Initialize DB");
        JButton saveBtn = new JButton("Save");
        JButton cancelBtn = new JButton("Cancel");

        testBtn.addActionListener(e -> onTestAndInit());
        saveBtn.addActionListener(e -> onSaveOnly());
        cancelBtn.addActionListener(e -> dispose());

        buttons.add(testBtn);
        buttons.add(saveBtn);
        buttons.add(cancelBtn);

        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
    }

    private void addRow(JPanel panel, GridBagConstraints gbc, int row, String label, java.awt.Component field) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0.0;
        panel.add(new JLabel(label), gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(field, gbc);
    }

    private boolean applyInputsToConfig() {
        try {
            int port = Integer.parseInt(portField.getText().trim());
            DatabaseConfig cfg = controller.getConnectionManager().getConfig();
            cfg.setHost(hostField.getText().trim());
            cfg.setPort(port);
            cfg.setDatabaseName(dbNameField.getText().trim());
            cfg.setUsername(userField.getText().trim());
            cfg.setPassword(new String(passwordField.getPassword()));
            cfg.saveUserOverride();
            return true;
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Port must be a valid integer.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
            return false;
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to save config: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private void onTestAndInit() {
        if (!applyInputsToConfig()) {
            return;
        }
        String err = controller.testAndInitializeDatabase();
        if (err == null) {
            JOptionPane.showMessageDialog(
                    this,
                    "Connected to MySQL and verified/initialized database schema successfully!",
                    "Connection Success",
                    JOptionPane.INFORMATION_MESSAGE
            );
        } else {
            JOptionPane.showMessageDialog(this, err, "MySQL Connection Failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void onSaveOnly() {
        if (applyInputsToConfig()) {
            dispose();
        }
    }
}

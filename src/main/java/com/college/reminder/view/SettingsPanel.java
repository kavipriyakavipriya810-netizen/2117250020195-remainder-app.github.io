package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.hardware.Esp32SerialManager;
import com.college.reminder.model.ApplicationSettings;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.User;
import com.college.reminder.util.DesktopSoundPlayer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;

/**
 * Settings screen for desktop notifications, default reminder intervals,
 * ESP32 COM port selection, buzzer duration/repeat configuration, and hardware diagnostics.
 */
public class SettingsPanel extends JPanel {

    private final AppController controller;
    private final User currentUser;

    private final JCheckBox buzzerEnabledBox = new JCheckBox("Enable ESP32 Buzzer Alerts");
    private final JCheckBox desktopNotifBox = new JCheckBox("Enable Java Swing Desktop Notifications");
    private final JCheckBox autoConnectBox = new JCheckBox("Auto-connect to saved ESP32 COM port on sign-in");
    private final JTextField defaultIntervalsField = new JTextField("60,30,15", 20);

    private final JComboBox<String> portCombo = new JComboBox<>();
    private final JComboBox<Integer> baudCombo = new JComboBox<>(new Integer[]{115200, 9600, 57600});
    private final JSpinner buzzerDurationSpinner = new JSpinner(new SpinnerNumberModel(2000, 200, 15000, 250));
    private final JSpinner buzzerRepeatSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 10, 1));

    private final JLabel hwStatusLabel = new JLabel("ESP32 Status: Disconnected");

    public SettingsPanel(AppController controller, User currentUser) {
        this.controller = controller;
        this.currentUser = currentUser;

        setLayout(new BorderLayout(12, 12));
        setBackground(ThemePalette.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        initUi();
    }

    private void initUi() {
        JLabel title = new JLabel("System & ESP32 Hardware Settings");
        title.setFont(ThemePalette.FONT_TITLE);
        title.setForeground(ThemePalette.TEXT_PRIMARY);
        add(title, BorderLayout.NORTH);

        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(ThemePalette.BG_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(18, 20, 18, 20)
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Notification preferences
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        card.add(desktopNotifBox, gbc);

        gbc.gridy = 1;
        card.add(buzzerEnabledBox, gbc);

        gbc.gridy = 2;
        card.add(autoConnectBox, gbc);

        // Default intervals
        addRow(card, gbc, 3, "Default Reminder Intervals (min, comma-separated):", defaultIntervalsField);

        // Buzzer duration & repeat
        addRow(card, gbc, 4, "Buzzer Alert Duration (ms):", buzzerDurationSpinner);
        addRow(card, gbc, 5, "Buzzer Repeat Count:", buzzerRepeatSpinner);

        // Serial port row
        JPanel portPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        portPanel.setOpaque(false);
        portCombo.setEditable(true);
        JButton refreshPortsBtn = new JButton("Detect COM Ports");
        refreshPortsBtn.addActionListener(e -> refreshComPorts());
        JButton connectBtn = new JButton("Connect ESP32");
        connectBtn.setBackground(ThemePalette.SUCCESS);
        connectBtn.setForeground(Color.WHITE);
        connectBtn.addActionListener(e -> connectHardware());
        JButton disconnectBtn = new JButton("Disconnect");
        disconnectBtn.addActionListener(e -> {
            controller.getSerialManager().disconnect();
            updateConnectionLabel(false, "", "Disconnected");
        });
        portPanel.add(portCombo);
        portPanel.add(refreshPortsBtn);
        portPanel.add(connectBtn);
        portPanel.add(disconnectBtn);
        addRow(card, gbc, 6, "ESP32 Serial Port:", portPanel);

        addRow(card, gbc, 7, "Serial Baud Rate:", baudCombo);

        // Status + Test buttons
        hwStatusLabel.setFont(ThemePalette.FONT_BODY_BOLD);
        gbc.gridx = 0;
        gbc.gridy = 8;
        gbc.gridwidth = 2;
        card.add(hwStatusLabel, gbc);

        JPanel testPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        testPanel.setOpaque(false);
        testPanel.setBorder(BorderFactory.createTitledBorder("Hardware & Database Verification"));

        JButton testSoundBtn = new JButton("Test Laptop Sound");
        testSoundBtn.addActionListener(e -> testDesktopSound());

        JButton testBuzzerBtn = new JButton("Test Buzzer");
        testBuzzerBtn.addActionListener(e -> testBuzzer());

        JButton testLcdBtn = new JButton("Test 16x2 LCD");
        testLcdBtn.addActionListener(e -> testLcd());

        JButton clearHwBtn = new JButton("Clear LCD & Stop Buzzer");
        clearHwBtn.addActionListener(e -> controller.getSerialManager().clearDisplayAndBuzzer());

        JButton dbConfigBtn = new JButton("MySQL Database Settings");
        dbConfigBtn.addActionListener(e -> {
            JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(this);
            new DatabaseConfigDialog(owner, controller).setVisible(true);
        });

        testPanel.add(testSoundBtn);
        testPanel.add(testBuzzerBtn);
        testPanel.add(testLcdBtn);
        testPanel.add(clearHwBtn);
        testPanel.add(dbConfigBtn);

        gbc.gridy = 9;
        card.add(testPanel, gbc);

        // Save button
        JPanel saveRow = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        saveRow.setOpaque(false);
        JButton saveBtn = new JButton("Save Settings");
        saveBtn.setBackground(ThemePalette.PRIMARY);
        saveBtn.setForeground(Color.WHITE);
        saveBtn.setFont(ThemePalette.FONT_BODY_BOLD);
        saveBtn.addActionListener(e -> saveSettings());
        saveRow.add(saveBtn);

        gbc.gridy = 10;
        card.add(saveRow, gbc);

        add(new JScrollPane(card), BorderLayout.CENTER);
    }

    private void addRow(JPanel panel, GridBagConstraints gbc, int row, String label, java.awt.Component comp) {
        gbc.gridwidth = 1;
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0.0;
        JLabel lbl = new JLabel(label);
        lbl.setFont(ThemePalette.FONT_BODY_BOLD);
        panel.add(lbl, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(comp, gbc);
    }

    public void refreshData() {
        ApplicationSettings s = controller.getSettingsService().getCurrentSettings(currentUser.getId());
        buzzerEnabledBox.setSelected(s.isBuzzerEnabled());
        desktopNotifBox.setSelected(s.isDesktopNotificationsEnabled());
        autoConnectBox.setSelected(s.isAutoConnectHardware());
        defaultIntervalsField.setText(s.getDefaultIntervals());
        buzzerDurationSpinner.setValue(s.getBuzzerDurationMs());
        buzzerRepeatSpinner.setValue(s.getBuzzerRepeatCount());
        baudCombo.setSelectedItem(s.getBaudRate());

        refreshComPorts();
        if (!s.getSerialPort().isBlank()) {
            portCombo.setSelectedItem(s.getSerialPort());
        }

        boolean connected = controller.getSerialManager().isConnected();
        updateConnectionLabel(
                connected,
                controller.getSerialManager().getConnectedPortName(),
                connected ? "Connected" : "Disconnected"
        );
    }

    public void refreshComPorts() {
        Object currentSelection = portCombo.getSelectedItem();
        portCombo.removeAllItems();
        List<Esp32SerialManager.PortInfo> ports = controller.getSerialManager().listAvailablePorts();
        for (Esp32SerialManager.PortInfo p : ports) {
            portCombo.addItem(p.systemPortName());
        }
        if (currentSelection != null && !currentSelection.toString().isBlank()) {
            portCombo.setSelectedItem(currentSelection.toString());
        }
    }

    public void updateConnectionLabel(boolean connected, String port, String message) {
        if (connected) {
            hwStatusLabel.setText("ESP32 Status: Connected on " + port);
            hwStatusLabel.setForeground(ThemePalette.SUCCESS);
        } else {
            hwStatusLabel.setText("ESP32 Status: " + (message != null && !message.isBlank() ? message : "Disconnected"));
            hwStatusLabel.setForeground(ThemePalette.DANGER);
        }
    }

    private void connectHardware() {
        String selectedPort = portCombo.getSelectedItem() != null ? portCombo.getSelectedItem().toString().trim() : "";
        int baud = baudCombo.getSelectedItem() instanceof Integer i ? i : 115200;
        if (selectedPort.isBlank()) {
            JOptionPane.showMessageDialog(this, "Select or enter a COM port (e.g. COM3) first.", "No Port Selected", JOptionPane.WARNING_MESSAGE);
            return;
        }
        new Thread(() -> {
            boolean ok = controller.getSerialManager().connect(selectedPort, baud);
            SwingUtilities.invokeLater(() -> {
                if (!ok) {
                    JOptionPane.showMessageDialog(
                            this,
                            "Could not connect to ESP32 on " + selectedPort + ". Check USB cable, driver, and Serial Monitor.",
                            "Connection Failed",
                            JOptionPane.ERROR_MESSAGE
                    );
                }
            });
        }, "esp32-manual-connect").start();
    }

    private void testDesktopSound() {
        System.out.println("[UI] 'Test Laptop Sound' button pressed.");
        long triggerId = DesktopSoundPlayer.playReminderChimeAsync(
                PriorityLevel.HIGH,
                "Settings -> Test Laptop Sound button",
                result -> SwingUtilities.invokeLater(() -> {
                    if (result.played()) {
                        hwStatusLabel.setText("Laptop Audio (#" + result.triggerId() + "): "
                                + result.method() + " - " + result.detail());
                        hwStatusLabel.setForeground(ThemePalette.SUCCESS);
                    } else {
                        JOptionPane.showMessageDialog(
                                this,
                                result.detail(),
                                "Laptop Audio Failed",
                                JOptionPane.WARNING_MESSAGE
                        );
                    }
                })
        );
        hwStatusLabel.setText("Laptop Audio (#" + triggerId + "): Playing test chime...");
        hwStatusLabel.setForeground(ThemePalette.PRIMARY);
    }

    private void testBuzzer() {
        int dur = (Integer) buzzerDurationSpinner.getValue();
        int rep = (Integer) buzzerRepeatSpinner.getValue();
        new Thread(() -> {
            boolean ack = controller.getSerialManager().sendBuzzTest(dur, rep);
            SwingUtilities.invokeLater(() -> {
                if (ack) {
                    JOptionPane.showMessageDialog(this, "ESP32 acknowledged buzzer test!", "Hardware Test OK", JOptionPane.INFORMATION_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(this, "No ACK from ESP32. Verify connection.", "Hardware Test Failed", JOptionPane.WARNING_MESSAGE);
                }
            });
        }, "esp32-test-buzz").start();
    }

    private void testLcd() {
        new Thread(() -> {
            boolean ack = controller.getSerialManager().sendLcdTest("SMART REMINDER", "LCD TEST OK!");
            SwingUtilities.invokeLater(() -> {
                if (ack) {
                    JOptionPane.showMessageDialog(this, "ESP32 acknowledged 16x2 LCD test!", "LCD Test OK", JOptionPane.INFORMATION_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(this, "No ACK from ESP32. Verify connection.", "LCD Test Failed", JOptionPane.WARNING_MESSAGE);
                }
            });
        }, "esp32-test-lcd").start();
    }

    private void saveSettings() {
        try {
            ApplicationSettings s = controller.getSettingsService().getCurrentSettings(currentUser.getId());
            s.setBuzzerEnabled(buzzerEnabledBox.isSelected());
            s.setDesktopNotificationsEnabled(desktopNotifBox.isSelected());
            s.setAutoConnectHardware(autoConnectBox.isSelected());
            s.setDefaultIntervals(defaultIntervalsField.getText());
            s.setBuzzerDurationMs((Integer) buzzerDurationSpinner.getValue());
            s.setBuzzerRepeatCount((Integer) buzzerRepeatSpinner.getValue());
            s.setSerialPort(portCombo.getSelectedItem() != null ? portCombo.getSelectedItem().toString() : "");
            s.setBaudRate(baudCombo.getSelectedItem() instanceof Integer i ? i : 115200);

            controller.getSettingsService().save(s);
            JOptionPane.showMessageDialog(this, "Settings saved to MySQL!", "Saved", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error saving settings: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}

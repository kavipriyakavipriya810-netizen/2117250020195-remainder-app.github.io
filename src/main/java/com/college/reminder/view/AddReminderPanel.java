package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.model.ApplicationSettings;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.model.User;
import com.college.reminder.util.DateTimeUtil;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Form screen for adding a new reminder or editing an existing reminder,
 * supporting multiple standard and custom alert schedules for a single task.
 */
public class AddReminderPanel extends JPanel {

    private final AppController controller;
    private final User currentUser;
    private final Runnable onSaveSuccess;

    private Long editingReminderId = null;

    private final JLabel headerLabel = new JLabel("Add New College Reminder");
    private final JTextField taskNameField = new JTextField(28);
    private final JTextField subjectField = new JTextField(28);
    private final JComboBox<TaskCategory> categoryCombo = new JComboBox<>(TaskCategory.values());
    private final JComboBox<PriorityLevel> priorityCombo = new JComboBox<>(PriorityLevel.values());
    private final JTextField dueDateField = new JTextField(12);
    private final JTextField dueTimeField = new JTextField(10);
    private final JTextArea descriptionArea = new JTextArea(4, 28);

    private final JCheckBox chk60Min = new JCheckBox("1 hour before (60 min)", true);
    private final JCheckBox chk30Min = new JCheckBox("30 minutes before", true);
    private final JCheckBox chk15Min = new JCheckBox("15 minutes before", true);
    private final JCheckBox chkAtDeadline = new JCheckBox("At deadline (0 min)", false);

    private final JSpinner customMinutesSpinner = new JSpinner(new SpinnerNumberModel(45, 1, 10080, 5));
    private final JTextField customDateField = new JTextField(10);
    private final JTextField customTimeField = new JTextField(8);

    private final DefaultListModel<CustomAlertEntry> customListModel = new DefaultListModel<>();
    private final JList<CustomAlertEntry> customAlertsList = new JList<>(customListModel);

    private final JButton saveButton = new JButton("Save Reminder");
    private final JButton cancelEditButton = new JButton("Clear / New Form");

    private record CustomAlertEntry(Integer offsetMinutes, LocalDateTime exactDateTime, String display) {
        @Override
        public String toString() {
            return display;
        }
    }

    public AddReminderPanel(AppController controller, User currentUser, Runnable onSaveSuccess) {
        this.controller = controller;
        this.currentUser = currentUser;
        this.onSaveSuccess = onSaveSuccess;

        setLayout(new BorderLayout(12, 12));
        setBackground(ThemePalette.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        initUi();
        resetToNewMode();
    }

    private void initUi() {
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        headerLabel.setFont(ThemePalette.FONT_TITLE);
        headerLabel.setForeground(ThemePalette.TEXT_PRIMARY);
        top.add(headerLabel, BorderLayout.WEST);
        add(top, BorderLayout.NORTH);

        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(ThemePalette.BG_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(18, 20, 18, 20)
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);
        gbc.anchor = GridBagConstraints.NORTHWEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        addRow(card, gbc, 0, "Task Name *:", taskNameField);
        addRow(card, gbc, 1, "Subject Name *:", subjectField);
        addRow(card, gbc, 2, "Category *:", categoryCombo);
        addRow(card, gbc, 3, "Priority Level *:", priorityCombo);

        // Date & Time row
        JPanel dateTimePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        dateTimePanel.setOpaque(false);
        dateTimePanel.add(new JLabel("Date (YYYY-MM-DD):"));
        dateTimePanel.add(dueDateField);
        dateTimePanel.add(new JLabel("Time (HH:mm or 10:00 AM):"));
        dateTimePanel.add(dueTimeField);
        JButton todayBtn = new JButton("Today");
        todayBtn.addActionListener(e -> dueDateField.setText(LocalDate.now().format(DateTimeUtil.DATE_FMT)));
        JButton tomorrowBtn = new JButton("Tomorrow");
        tomorrowBtn.addActionListener(e -> dueDateField.setText(LocalDate.now().plusDays(1).format(DateTimeUtil.DATE_FMT)));
        dateTimePanel.add(todayBtn);
        dateTimePanel.add(tomorrowBtn);
        addRow(card, gbc, 4, "Due Date & Time *:", dateTimePanel);

        // Description
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);
        JScrollPane descScroll = new JScrollPane(descriptionArea);
        descScroll.setPreferredSize(new Dimension(380, 76));
        addRow(card, gbc, 5, "Task Description:", descScroll);

        // Standard Reminder Intervals
        JPanel stdPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        stdPanel.setOpaque(false);
        stdPanel.add(chk60Min);
        stdPanel.add(chk30Min);
        stdPanel.add(chk15Min);
        stdPanel.add(chkAtDeadline);
        addRow(card, gbc, 6, "Reminder Before *:", stdPanel);

        // Custom Reminder Controls
        JPanel customBox = new JPanel(new BorderLayout(8, 8));
        customBox.setOpaque(false);
        customBox.setBorder(BorderFactory.createTitledBorder("Custom Reminder Settings (Multiple Alerts Supported)"));

        JPanel customControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        customControls.setOpaque(false);
        customControls.add(new JLabel("Minutes before:"));
        customControls.add(customMinutesSpinner);
        JButton addMinBtn = new JButton("+ Add Offset");
        addMinBtn.addActionListener(e -> addCustomOffset());
        customControls.add(addMinBtn);

        customControls.add(new JLabel("  OR Exact (YYYY-MM-DD HH:mm):"));
        customDateField.setToolTipText("YYYY-MM-DD");
        customTimeField.setToolTipText("HH:mm");
        customControls.add(customDateField);
        customControls.add(customTimeField);
        JButton addExactBtn = new JButton("+ Add Exact Time");
        addExactBtn.addActionListener(e -> addCustomExactTime());
        customControls.add(addExactBtn);

        JButton removeCustomBtn = new JButton("Remove Selected");
        removeCustomBtn.addActionListener(e -> {
            int idx = customAlertsList.getSelectedIndex();
            if (idx >= 0) {
                customListModel.remove(idx);
            }
        });
        customControls.add(removeCustomBtn);

        JScrollPane customScroll = new JScrollPane(customAlertsList);
        customScroll.setPreferredSize(new Dimension(420, 78));

        customBox.add(customControls, BorderLayout.NORTH);
        customBox.add(customScroll, BorderLayout.CENTER);

        gbc.gridx = 0;
        gbc.gridy = 7;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        card.add(customBox, gbc);

        // Save / Clear buttons
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        btnRow.setOpaque(false);
        cancelEditButton.addActionListener(e -> resetToNewMode());
        saveButton.setBackground(ThemePalette.PRIMARY);
        saveButton.setForeground(Color.WHITE);
        saveButton.setFont(ThemePalette.FONT_BODY_BOLD);
        saveButton.addActionListener(e -> handleSave());
        btnRow.add(cancelEditButton);
        btnRow.add(saveButton);

        gbc.gridy = 8;
        card.add(btnRow, gbc);

        JScrollPane mainScroll = new JScrollPane(card);
        mainScroll.setBorder(null);
        add(mainScroll, BorderLayout.CENTER);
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

    private void addCustomOffset() {
        int mins = (Integer) customMinutesSpinner.getValue();
        for (int i = 0; i < customListModel.size(); i++) {
            CustomAlertEntry existing = customListModel.get(i);
            if (existing.offsetMinutes() != null && existing.offsetMinutes() == mins) {
                return;
            }
        }
        customListModel.addElement(new CustomAlertEntry(mins, null, mins + " minutes before deadline"));
    }

    private void addCustomExactTime() {
        try {
            LocalDate d = DateTimeUtil.parseDate(customDateField.getText());
            LocalTime t = DateTimeUtil.parseTime(customTimeField.getText());
            LocalDateTime dt = LocalDateTime.of(d, t);
            customListModel.addElement(new CustomAlertEntry(null, dt, "Exact: " + DateTimeUtil.formatDisplay(dt)));
            customDateField.setText("");
            customTimeField.setText("");
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid Custom Time", JOptionPane.WARNING_MESSAGE);
        }
    }

    public void resetToNewMode() {
        editingReminderId = null;
        headerLabel.setText("Add New College Reminder");
        saveButton.setText("Save Reminder");

        taskNameField.setText("");
        subjectField.setText("");
        descriptionArea.setText("");
        categoryCombo.setSelectedItem(TaskCategory.ASSIGNMENT);
        priorityCombo.setSelectedItem(PriorityLevel.MEDIUM);
        dueDateField.setText(LocalDate.now().plusDays(1).format(DateTimeUtil.DATE_FMT));
        dueTimeField.setText("10:00");
        customDateField.setText("");
        customTimeField.setText("");
        customListModel.clear();

        ApplicationSettings settings = controller.getSettingsService().getCurrentSettings(currentUser.getId());
        List<Integer> defaults = settings.getDefaultIntervalMinutesList();
        chk60Min.setSelected(defaults.contains(60) || defaults.isEmpty());
        chk30Min.setSelected(defaults.contains(30) || defaults.isEmpty());
        chk15Min.setSelected(defaults.contains(15) || defaults.isEmpty());
        chkAtDeadline.setSelected(defaults.contains(0));

        for (Integer m : defaults) {
            if (m != 60 && m != 30 && m != 15 && m != 0) {
                customListModel.addElement(new CustomAlertEntry(m, null, m + " minutes before deadline"));
            }
        }
    }

    public void loadReminderForEdit(Reminder reminder) {
        if (reminder == null) {
            return;
        }
        this.editingReminderId = reminder.getId();
        headerLabel.setText("Edit Reminder #" + reminder.getId());
        saveButton.setText("Update Reminder");

        taskNameField.setText(reminder.getTaskName());
        subjectField.setText(reminder.getSubjectName());
        descriptionArea.setText(reminder.getTaskDescription());
        categoryCombo.setSelectedItem(reminder.getCategory());
        priorityCombo.setSelectedItem(reminder.getPriorityLevel());
        dueDateField.setText(reminder.getDueDateTime().toLocalDate().format(DateTimeUtil.DATE_FMT));
        dueTimeField.setText(reminder.getDueDateTime().toLocalTime().format(DateTimeUtil.TIME_24_FMT));

        chk60Min.setSelected(false);
        chk30Min.setSelected(false);
        chk15Min.setSelected(false);
        chkAtDeadline.setSelected(false);
        customListModel.clear();

        for (ReminderSchedule s : reminder.getSchedules()) {
            if ("Custom Alert".equalsIgnoreCase(s.getLabel())) {
                customListModel.addElement(new CustomAlertEntry(
                        null,
                        s.getTriggerDateTime(),
                        "Exact: " + DateTimeUtil.formatDisplay(s.getTriggerDateTime())
                ));
            } else if (s.getOffsetMinutes() == 60) {
                chk60Min.setSelected(true);
            } else if (s.getOffsetMinutes() == 30) {
                chk30Min.setSelected(true);
            } else if (s.getOffsetMinutes() == 15) {
                chk15Min.setSelected(true);
            } else if (s.getOffsetMinutes() == 0) {
                chkAtDeadline.setSelected(true);
            } else {
                customListModel.addElement(new CustomAlertEntry(
                        s.getOffsetMinutes(),
                        null,
                        s.getOffsetMinutes() + " minutes before deadline"
                ));
            }
        }
    }

    private void handleSave() {
        try {
            LocalDate date = DateTimeUtil.parseDate(dueDateField.getText());
            LocalTime time = DateTimeUtil.parseTime(dueTimeField.getText());
            LocalDateTime dueDateTime = LocalDateTime.of(date, time);

            List<Integer> offsets = new ArrayList<>();
            if (chk60Min.isSelected()) {
                offsets.add(60);
            }
            if (chk30Min.isSelected()) {
                offsets.add(30);
            }
            if (chk15Min.isSelected()) {
                offsets.add(15);
            }
            if (chkAtDeadline.isSelected()) {
                offsets.add(0);
            }

            List<LocalDateTime> exactTimes = new ArrayList<>();
            for (int i = 0; i < customListModel.size(); i++) {
                CustomAlertEntry entry = customListModel.get(i);
                if (entry.offsetMinutes() != null) {
                    offsets.add(entry.offsetMinutes());
                } else if (entry.exactDateTime() != null) {
                    exactTimes.add(entry.exactDateTime());
                }
            }

            if (editingReminderId == null) {
                controller.getReminderService().addReminder(
                        currentUser.getId(),
                        taskNameField.getText(),
                        descriptionArea.getText(),
                        (TaskCategory) categoryCombo.getSelectedItem(),
                        subjectField.getText(),
                        dueDateTime,
                        (PriorityLevel) priorityCombo.getSelectedItem(),
                        offsets,
                        exactTimes
                );
                JOptionPane.showMessageDialog(
                        this,
                        "Reminder saved to MySQL and scheduled in PriorityQueue!",
                        "Reminder Created",
                        JOptionPane.INFORMATION_MESSAGE
                );
            } else {
                controller.getReminderService().updateReminder(
                        editingReminderId,
                        currentUser.getId(),
                        taskNameField.getText(),
                        descriptionArea.getText(),
                        (TaskCategory) categoryCombo.getSelectedItem(),
                        subjectField.getText(),
                        dueDateTime,
                        (PriorityLevel) priorityCombo.getSelectedItem(),
                        offsets,
                        exactTimes
                );
                JOptionPane.showMessageDialog(
                        this,
                        "Reminder updated and PriorityQueue rescheduled!",
                        "Reminder Updated",
                        JOptionPane.INFORMATION_MESSAGE
                );
            }

            resetToNewMode();
            if (onSaveSuccess != null) {
                onSaveSuccess.run();
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Could Not Save Reminder", JOptionPane.ERROR_MESSAGE);
        }
    }
}

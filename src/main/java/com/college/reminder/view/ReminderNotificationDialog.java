package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.model.NotificationHistory;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.util.DateTimeUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Frame;

/**
 * Interactive Java Swing reminder notification dialog supporting
 * Snooze, Dismiss, and Mark as Completed actions.
 */
public class ReminderNotificationDialog extends JDialog {

    private final AppController controller;
    private final ReminderTask task;
    private final NotificationHistory history;

    public ReminderNotificationDialog(
            Frame owner,
            AppController controller,
            ReminderTask task,
            NotificationHistory history,
            boolean missedAlert
    ) {
        super(owner, missedAlert ? "Missed College Reminder!" : "College Reminder Alert!", false);
        this.controller = controller;
        this.task = task;
        this.history = history;

        setAlwaysOnTop(true);
        setResizable(false);
        initUi(missedAlert);
        pack();
        setLocationRelativeTo(owner);
    }

    private void initUi(boolean missedAlert) {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(Color.WHITE);
        root.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));

        JPanel banner = new JPanel(new BorderLayout());
        banner.setBackground(missedAlert ? ThemePalette.WARNING : ThemePalette.PRIMARY);
        banner.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        JLabel title = new JLabel(missedAlert ? "MISSED REMINDER ALERT" : "UPCOMING DEADLINE REMINDER");
        title.setFont(ThemePalette.FONT_SUBTITLE);
        title.setForeground(Color.WHITE);
        banner.add(title, BorderLayout.WEST);
        root.add(banner, BorderLayout.NORTH);

        JPanel info = new JPanel();
        info.setOpaque(false);
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));

        JLabel taskLabel = new JLabel(task.getTaskName());
        taskLabel.setFont(ThemePalette.FONT_TITLE);
        taskLabel.setForeground(ThemePalette.TEXT_PRIMARY);

        JLabel subjectLabel = new JLabel("Subject: " + task.getSubjectName() + "  |  Category: " + task.getCategory().getDisplayName());
        subjectLabel.setFont(ThemePalette.FONT_BODY_BOLD);
        subjectLabel.setForeground(ThemePalette.TEXT_MUTED);

        JLabel dueLabel = new JLabel("Deadline: " + DateTimeUtil.formatDisplay(task.getDueDateTime()));
        dueLabel.setFont(ThemePalette.FONT_BODY_BOLD);
        dueLabel.setForeground(ThemePalette.DANGER);

        JLabel triggerLabel = new JLabel("Alert Type: " + task.getScheduleLabel()
                + "  |  Priority: " + task.getPriorityLevel().getDisplayName());
        triggerLabel.setFont(ThemePalette.FONT_BODY);

        info.add(taskLabel);
        info.add(Box.createVerticalStrut(6));
        info.add(subjectLabel);
        info.add(Box.createVerticalStrut(4));
        info.add(dueLabel);
        info.add(Box.createVerticalStrut(4));
        info.add(triggerLabel);

        if (task.getTaskDescription() != null && !task.getTaskDescription().isBlank()) {
            info.add(Box.createVerticalStrut(6));
            JLabel descLabel = new JLabel("<html><body style='width:380px'>" + escapeHtml(task.getTaskDescription()) + "</body></html>");
            descLabel.setFont(ThemePalette.FONT_SMALL);
            info.add(descLabel);
        }

        if (history != null && history.isHardwareSent()) {
            info.add(Box.createVerticalStrut(8));
            JLabel hw = new JLabel(history.isHardwareAck()
                    ? "ESP32 Hardware: LCD & Buzzer Alert Triggered (ACK)"
                    : "ESP32 Hardware: Command Sent (No ACK)");
            hw.setFont(ThemePalette.FONT_SMALL);
            hw.setForeground(history.isHardwareAck() ? ThemePalette.SUCCESS : ThemePalette.WARNING);
            info.add(hw);
        }

        root.add(info, BorderLayout.CENTER);

        // Actions: Snooze + Dismiss + Mark Completed
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        actions.setOpaque(false);

        JComboBox<Integer> snoozeMinsCombo = new JComboBox<>(new Integer[]{5, 10, 15, 30});
        JButton snoozeBtn = new JButton("Snooze (min)");
        snoozeBtn.addActionListener(e -> {
            int mins = (Integer) snoozeMinsCombo.getSelectedItem();
            controller.getReminderService().snoozeReminder(task, history != null ? history.getId() : 0L, mins);
            controller.getSerialManager().clearDisplayAndBuzzer();
            dispose();
        });

        JButton dismissBtn = new JButton("Dismiss");
        dismissBtn.addActionListener(e -> {
            controller.getReminderService().dismissReminder(task, history != null ? history.getId() : 0L);
            controller.getSerialManager().clearDisplayAndBuzzer();
            dispose();
        });

        JButton completeBtn = new JButton("Mark as Completed");
        completeBtn.setBackground(ThemePalette.SUCCESS);
        completeBtn.setForeground(Color.WHITE);
        completeBtn.setFont(ThemePalette.FONT_BODY_BOLD);
        completeBtn.addActionListener(e -> {
            try {
                controller.getReminderService().markAsCompleted(
                        task.getReminderId(),
                        task.getUserId(),
                        history != null ? history.getId() : 0L,
                        "Completed from reminder alert"
                );
                controller.getSerialManager().clearDisplayAndBuzzer();
                dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        actions.add(snoozeMinsCombo);
        actions.add(snoozeBtn);
        actions.add(dismissBtn);
        actions.add(completeBtn);
        root.add(actions, BorderLayout.SOUTH);

        setContentPane(root);
    }

    private String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}

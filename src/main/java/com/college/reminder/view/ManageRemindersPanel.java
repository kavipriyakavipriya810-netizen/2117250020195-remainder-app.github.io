package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.model.TaskStatus;
import com.college.reminder.model.User;
import com.college.reminder.util.DateTimeUtil;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Manage Reminders screen: view, search, filter by category/status,
 * sort by deadline, edit, delete, and mark tasks as completed.
 */
public class ManageRemindersPanel extends JPanel {

    private final AppController controller;
    private final User currentUser;
    private final Consumer<Reminder> onEditReminder;

    private final JTextField searchField = new JTextField(18);
    private final JComboBox<Object> categoryFilterCombo = new JComboBox<>();
    private final JComboBox<Object> statusFilterCombo = new JComboBox<>();
    private final JComboBox<String> sortCombo = new JComboBox<>(new String[]{
            "Deadline: Earliest First",
            "Deadline: Latest First"
    });

    private final DefaultTableModel tableModel;
    private final JTable table;
    private final JTextArea detailsArea = new JTextArea(4, 40);

    private List<Reminder> displayedReminders = new ArrayList<>();

    public ManageRemindersPanel(AppController controller, User currentUser, Consumer<Reminder> onEditReminder) {
        this.controller = controller;
        this.currentUser = currentUser;
        this.onEditReminder = onEditReminder;

        this.tableModel = new DefaultTableModel(
                new Object[]{"ID", "Task Name", "Subject", "Category", "Due Deadline", "Priority", "Status", "Alerts"},
                0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        this.table = new JTable(tableModel);

        setLayout(new BorderLayout(12, 12));
        setBackground(ThemePalette.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        initUi();
    }

    private void initUi() {
        JPanel top = new JPanel(new BorderLayout(8, 10));
        top.setOpaque(false);

        JLabel title = new JLabel("Manage Reminders");
        title.setFont(ThemePalette.FONT_TITLE);
        title.setForeground(ThemePalette.TEXT_PRIMARY);
        top.add(title, BorderLayout.NORTH);

        // Filter bar
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        filters.setBackground(ThemePalette.BG_CARD);
        filters.setBorder(BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT));

        categoryFilterCombo.addItem("All Categories");
        for (TaskCategory c : TaskCategory.values()) {
            categoryFilterCombo.addItem(c);
        }

        statusFilterCombo.addItem("All Statuses");
        for (TaskStatus s : TaskStatus.values()) {
            statusFilterCombo.addItem(s);
        }

        filters.add(new JLabel("Search:"));
        filters.add(searchField);
        filters.add(new JLabel("Category:"));
        filters.add(categoryFilterCombo);
        filters.add(new JLabel("Status:"));
        filters.add(statusFilterCombo);
        filters.add(new JLabel("Sort:"));
        filters.add(sortCombo);

        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.addActionListener(e -> refreshData());
        filters.add(refreshBtn);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                refreshData();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                refreshData();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                refreshData();
            }
        });
        categoryFilterCombo.addActionListener(e -> refreshData());
        statusFilterCombo.addActionListener(e -> refreshData());
        sortCombo.addActionListener(e -> refreshData());

        top.add(filters, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        // Table
        table.setRowHeight(28);
        table.setFont(ThemePalette.FONT_BODY);
        table.getTableHeader().setFont(ThemePalette.FONT_BODY_BOLD);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelectedDetails();
            }
        });

        table.getColumnModel().getColumn(0).setMaxWidth(55);
        table.getColumnModel().getColumn(5).setMaxWidth(90);
        table.getColumnModel().getColumn(6).setMaxWidth(95);
        table.getColumnModel().getColumn(7).setMaxWidth(65);

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setBorder(BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT));
        add(tableScroll, BorderLayout.CENTER);

        // Bottom: Selected reminder details + action buttons
        JPanel bottom = new JPanel(new BorderLayout(8, 8));
        bottom.setBackground(ThemePalette.BG_CARD);
        bottom.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));

        detailsArea.setEditable(false);
        detailsArea.setFont(ThemePalette.FONT_SMALL);
        detailsArea.setLineWrap(true);
        detailsArea.setWrapStyleWord(true);
        JScrollPane detailsScroll = new JScrollPane(detailsArea);
        detailsScroll.setPreferredSize(new Dimension(400, 80));
        bottom.add(detailsScroll, BorderLayout.CENTER);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btnPanel.setOpaque(false);

        JButton editBtn = new JButton("Edit Selected");
        editBtn.addActionListener(e -> handleEdit());

        JButton completeBtn = new JButton("Mark as Completed");
        completeBtn.setBackground(ThemePalette.SUCCESS);
        completeBtn.setForeground(Color.WHITE);
        completeBtn.setFont(ThemePalette.FONT_BODY_BOLD);
        completeBtn.addActionListener(e -> handleComplete());

        JButton deleteBtn = new JButton("Delete");
        deleteBtn.setBackground(ThemePalette.DANGER);
        deleteBtn.setForeground(Color.WHITE);
        deleteBtn.addActionListener(e -> handleDelete());

        btnPanel.add(editBtn);
        btnPanel.add(completeBtn);
        btnPanel.add(deleteBtn);
        bottom.add(btnPanel, BorderLayout.SOUTH);

        add(bottom, BorderLayout.SOUTH);
    }

    public void refreshData() {
        try {
            Object catObj = categoryFilterCombo.getSelectedItem();
            TaskCategory categoryFilter = (catObj instanceof TaskCategory tc) ? tc : null;

            Object statusObj = statusFilterCombo.getSelectedItem();
            TaskStatus statusFilter = (statusObj instanceof TaskStatus ts) ? ts : null;

            boolean sortAsc = sortCombo.getSelectedIndex() == 0;

            displayedReminders = controller.getReminderService().getReminders(
                    currentUser.getId(),
                    searchField.getText(),
                    categoryFilter,
                    statusFilter,
                    sortAsc
            );

            tableModel.setRowCount(0);
            for (Reminder r : displayedReminders) {
                tableModel.addRow(new Object[]{
                        r.getId(),
                        r.getTaskName(),
                        r.getSubjectName(),
                        r.getCategory().getDisplayName(),
                        DateTimeUtil.formatDisplay(r.getDueDateTime()),
                        r.getPriorityLevel().getDisplayName(),
                        r.getStatus().getDisplayName(),
                        r.getSchedules().size()
                });
            }
            detailsArea.setText("Select a reminder row above to inspect its description and scheduled alert times.");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error loading reminders: " + ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private Reminder getSelectedReminder() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= displayedReminders.size()) {
            return null;
        }
        return displayedReminders.get(row);
    }

    private void updateSelectedDetails() {
        Reminder r = getSelectedReminder();
        if (r == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Task: ").append(r.getTaskName())
                .append(" | Subject: ").append(r.getSubjectName())
                .append(" | Due: ").append(DateTimeUtil.formatDisplay(r.getDueDateTime())).append('\n');
        if (r.getTaskDescription() != null && !r.getTaskDescription().isBlank()) {
            sb.append("Description: ").append(r.getTaskDescription()).append('\n');
        }
        sb.append("Scheduled Alerts: ");
        if (r.getSchedules().isEmpty()) {
            sb.append("None");
        } else {
            for (int i = 0; i < r.getSchedules().size(); i++) {
                ReminderSchedule s = r.getSchedules().get(i);
                if (i > 0) {
                    sb.append("  |  ");
                }
                sb.append(DateTimeUtil.formatShort(s.getEffectiveTriggerTime()))
                        .append(" (").append(s.getLabel()).append(" - ").append(s.getStatus().name()).append(")");
            }
        }
        detailsArea.setText(sb.toString());
    }

    private void handleEdit() {
        Reminder selected = getSelectedReminder();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Please select a reminder to edit.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (onEditReminder != null) {
            onEditReminder.accept(selected);
        }
    }

    private void handleComplete() {
        Reminder selected = getSelectedReminder();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Please select a reminder to mark as completed.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (selected.getStatus() == TaskStatus.COMPLETED) {
            JOptionPane.showMessageDialog(this, "This task is already marked as completed.", "Already Completed", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String notes = JOptionPane.showInputDialog(this, "Optional completion notes:", "Mark Task Completed", JOptionPane.PLAIN_MESSAGE);
        if (notes == null) {
            return; // User pressed Cancel
        }
        try {
            controller.getReminderService().markAsCompleted(selected.getId(), currentUser.getId(), 0L, notes);
            refreshData();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Update Failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleDelete() {
        Reminder selected = getSelectedReminder();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Please select a reminder to delete.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Delete '" + selected.getTaskName() + "' and all its scheduled alerts?",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE
        );
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            controller.getReminderService().deleteReminder(selected.getId(), currentUser.getId());
            refreshData();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Delete Failed", JOptionPane.ERROR_MESSAGE);
        }
    }
}

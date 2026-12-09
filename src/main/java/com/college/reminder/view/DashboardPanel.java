package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.model.DashboardStats;
import com.college.reminder.model.NotificationHistory;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.User;
import com.college.reminder.util.DateTimeUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Dashboard view displaying KPI summary cards, upcoming deadlines,
 * today's scheduled reminders, and the live PriorityQueue head order.
 */
public class DashboardPanel extends JPanel {

    private final AppController controller;
    private final User currentUser;
    private final Runnable onQuickAddAction;

    private final JLabel totalValueLabel = new JLabel("0");
    private final JLabel pendingValueLabel = new JLabel("0");
    private final JLabel completedValueLabel = new JLabel("0");
    private final JLabel overdueValueLabel = new JLabel("0");

    private final DefaultListModel<String> upcomingModel = new DefaultListModel<>();
    private final DefaultListModel<String> todayModel = new DefaultListModel<>();
    private final DefaultListModel<String> queueModel = new DefaultListModel<>();
    private final DefaultListModel<String> historyModel = new DefaultListModel<>();

    public DashboardPanel(AppController controller, User currentUser, Runnable onQuickAddAction) {
        this.controller = controller;
        this.currentUser = currentUser;
        this.onQuickAddAction = onQuickAddAction;

        setLayout(new BorderLayout(14, 14));
        setBackground(ThemePalette.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));

        initUi();
    }

    private void initUi() {
        // Header row
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setOpaque(false);

        JPanel titleGroup = new JPanel();
        titleGroup.setOpaque(false);
        titleGroup.setLayout(new BoxLayout(titleGroup, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Dashboard");
        title.setFont(ThemePalette.FONT_TITLE);
        title.setForeground(ThemePalette.TEXT_PRIMARY);
        JLabel welcome = new JLabel("Welcome back, " + currentUser.getFullName() + " — stay ahead of your college deadlines");
        welcome.setFont(ThemePalette.FONT_BODY);
        welcome.setForeground(ThemePalette.TEXT_MUTED);
        titleGroup.add(title);
        titleGroup.add(welcome);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.addActionListener(e -> refreshData());
        JButton addBtn = new JButton("+ Add Reminder");
        addBtn.setBackground(ThemePalette.PRIMARY);
        addBtn.setForeground(Color.WHITE);
        addBtn.setFont(ThemePalette.FONT_BODY_BOLD);
        addBtn.addActionListener(e -> {
            if (onQuickAddAction != null) {
                onQuickAddAction.run();
            }
        });
        actions.add(refreshBtn);
        actions.add(addBtn);

        topBar.add(titleGroup, BorderLayout.WEST);
        topBar.add(actions, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        // Center content: KPI row + 2x2 grid of lists
        JPanel center = new JPanel(new BorderLayout(14, 14));
        center.setOpaque(false);

        JPanel cardsRow = new JPanel(new GridLayout(1, 4, 12, 12));
        cardsRow.setOpaque(false);
        cardsRow.add(createStatCard("Total Tasks", "All scheduled college activities", totalValueLabel, ThemePalette.PRIMARY, "\uD83D\uDCCB"));
        cardsRow.add(createStatCard("Pending Tasks", "Upcoming active tasks", pendingValueLabel, ThemePalette.WARNING, "\u23F3"));
        cardsRow.add(createStatCard("Completed Tasks", "Finished submissions & events", completedValueLabel, ThemePalette.SUCCESS, "\u2705"));
        cardsRow.add(createStatCard("Overdue Tasks", "Past deadline & incomplete", overdueValueLabel, ThemePalette.DANGER, "\u26A0"));
        center.add(cardsRow, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(2, 2, 14, 14));
        grid.setOpaque(false);
        grid.add(createListCard("Upcoming Deadlines", upcomingModel));
        grid.add(createListCard("Today's Reminders", todayModel));
        grid.add(createListCard("PriorityQueue Next Scheduled Alerts", queueModel));
        grid.add(createListCard("Recent Notification Log", historyModel));
        center.add(grid, BorderLayout.CENTER);

        add(center, BorderLayout.CENTER);
    }

    private JPanel createStatCard(String title, String subtitle, JLabel valueLabel, Color accent, String iconText) {
        JPanel card = new JPanel(new BorderLayout(8, 4));
        card.setBackground(ThemePalette.BG_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(4, 1, 1, 1, accent),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)
        ));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel lbl = new JLabel(title);
        lbl.setFont(ThemePalette.FONT_BODY_BOLD);
        lbl.setForeground(ThemePalette.TEXT_MUTED);
        JLabel icon = new JLabel(iconText);
        icon.setFont(new java.awt.Font("Segoe UI Emoji", java.awt.Font.PLAIN, 18));
        icon.setForeground(accent);
        top.add(lbl, BorderLayout.WEST);
        top.add(icon, BorderLayout.EAST);

        valueLabel.setFont(ThemePalette.FONT_KPI);
        valueLabel.setForeground(ThemePalette.TEXT_PRIMARY);
        valueLabel.setHorizontalAlignment(SwingConstants.LEFT);

        JLabel sub = new JLabel(subtitle);
        sub.setFont(ThemePalette.FONT_SMALL);
        sub.setForeground(ThemePalette.TEXT_MUTED);

        card.add(top, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        card.add(sub, BorderLayout.SOUTH);
        return card;
    }

    private JPanel createListCard(String title, DefaultListModel<String> model) {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBackground(ThemePalette.BG_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)
        ));

        JLabel header = new JLabel(title);
        header.setFont(ThemePalette.FONT_SUBTITLE);
        header.setForeground(ThemePalette.TEXT_PRIMARY);
        card.add(header, BorderLayout.NORTH);

        JList<String> list = new JList<>(model);
        list.setFont(ThemePalette.FONT_BODY);
        list.setFixedCellHeight(28);
        list.setSelectionBackground(new Color(232, 240, 254));
        list.setSelectionForeground(ThemePalette.TEXT_PRIMARY);

        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(240, 242, 247)));
        scroll.setPreferredSize(new Dimension(260, 170));
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    public void refreshData() {
        try {
            DashboardStats stats = controller.getReminderService().getDashboardStats(currentUser.getId());
            totalValueLabel.setText(String.valueOf(stats.getTotalTasks()));
            pendingValueLabel.setText(String.valueOf(stats.getPendingTasks()));
            completedValueLabel.setText(String.valueOf(stats.getCompletedTasks()));
            overdueValueLabel.setText(String.valueOf(stats.getOverdueTasks()));

            upcomingModel.clear();
            LocalDateTime now = LocalDateTime.now();
            List<Reminder> upcoming = controller.getReminderService().getUpcomingDeadlines(currentUser.getId(), 10);
            if (upcoming.isEmpty()) {
                upcomingModel.addElement("No upcoming pending deadlines.");
            } else {
                for (Reminder r : upcoming) {
                    upcomingModel.addElement(String.format(
                            "[%s] %s (%s) — %s (%s)",
                            r.getPriorityLevel().getDisplayName(),
                            r.getTaskName(),
                            r.getSubjectName(),
                            DateTimeUtil.formatShort(r.getDueDateTime()),
                            DateTimeUtil.describeTimeRemaining(r.getDueDateTime(), now)
                    ));
                }
            }

            todayModel.clear();
            List<ReminderTask> todayTasks = controller.getReminderService().getTodayReminders(currentUser.getId());
            if (todayTasks.isEmpty()) {
                todayModel.addElement("No reminders scheduled for today.");
            } else {
                for (ReminderTask t : todayTasks) {
                    todayModel.addElement(String.format(
                            "%s — %s (%s) [Due %s]",
                            DateTimeUtil.formatDueTime12h(t.getTriggerDateTime()),
                            t.getTaskName(),
                            t.getScheduleLabel(),
                            DateTimeUtil.formatDueTime12h(t.getDueDateTime())
                    ));
                }
            }

            queueModel.clear();
            List<ReminderTask> queued = controller.getReminderService().getPriorityQueueSnapshot();
            if (queued.isEmpty()) {
                queueModel.addElement("PriorityQueue is currently empty.");
            } else {
                int count = 0;
                for (ReminderTask qt : queued) {
                    if (++count > 12) {
                        break;
                    }
                    queueModel.addElement(String.format(
                            "#%d [%s] %s -> Alert at %s (%s)",
                            count,
                            qt.getPriorityLevel().getDisplayName(),
                            qt.getTaskName(),
                            DateTimeUtil.formatShort(qt.getTriggerDateTime()),
                            qt.getScheduleLabel()
                    ));
                }
            }

            historyModel.clear();
            List<NotificationHistory> logs = controller.getNotificationService().getRecentHistory(currentUser.getId(), 10);
            if (logs.isEmpty()) {
                historyModel.addElement("No notifications dispatched yet.");
            } else {
                for (NotificationHistory h : logs) {
                    String hwTag = h.isHardwareSent() ? (h.isHardwareAck() ? " [ESP32 ACK]" : " [ESP32 Sent]") : "";
                    historyModel.addElement(String.format(
                            "%s — %s%s (%s)",
                            DateTimeUtil.formatShort(h.getNotifiedAt()),
                            h.getTaskName(),
                            hwTag,
                            h.getActionTaken().name()
                    ));
                }
            }
        } catch (Exception ex) {
            upcomingModel.clear();
            upcomingModel.addElement("Error loading dashboard: " + ex.getMessage());
        }
    }
}

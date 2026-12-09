package com.college.reminder.view;

import com.college.reminder.controller.AppController;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.model.TaskStatus;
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
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Monthly Calendar view displaying upcoming assignments, projects,
 * examinations, seminars, and college events.
 */
public class CalendarPanel extends JPanel {

    private final AppController controller;
    private final User currentUser;

    private YearMonth displayedMonth = YearMonth.now();
    private LocalDate selectedDate = LocalDate.now();

    private final JLabel monthHeaderLabel = new JLabel("", SwingConstants.CENTER);
    private final JPanel gridPanel = new JPanel(new GridLayout(0, 7, 6, 6));
    private final JLabel selectedDateLabel = new JLabel();
    private final DefaultListModel<String> dayDetailsModel = new DefaultListModel<>();

    private Map<LocalDate, List<Reminder>> monthMap = new HashMap<>();

    public CalendarPanel(AppController controller, User currentUser) {
        this.controller = controller;
        this.currentUser = currentUser;

        setLayout(new BorderLayout(12, 12));
        setBackground(ThemePalette.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        initUi();
    }

    private void initUi() {
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);

        JLabel title = new JLabel("Academic Calendar");
        title.setFont(ThemePalette.FONT_TITLE);
        title.setForeground(ThemePalette.TEXT_PRIMARY);
        top.add(title, BorderLayout.WEST);

        JPanel nav = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        nav.setOpaque(false);
        JButton prevBtn = new JButton("< Previous");
        JButton todayBtn = new JButton("Today");
        JButton nextBtn = new JButton("Next >");

        prevBtn.addActionListener(e -> {
            displayedMonth = displayedMonth.minusMonths(1);
            refreshData();
        });
        todayBtn.addActionListener(e -> {
            displayedMonth = YearMonth.now();
            selectedDate = LocalDate.now();
            refreshData();
        });
        nextBtn.addActionListener(e -> {
            displayedMonth = displayedMonth.plusMonths(1);
            refreshData();
        });

        monthHeaderLabel.setFont(ThemePalette.FONT_SUBTITLE);
        monthHeaderLabel.setPreferredSize(new Dimension(170, 28));

        nav.add(prevBtn);
        nav.add(monthHeaderLabel);
        nav.add(nextBtn);
        nav.add(todayBtn);
        top.add(nav, BorderLayout.EAST);

        add(top, BorderLayout.NORTH);

        // Calendar grid container
        JPanel calendarCard = new JPanel(new BorderLayout(6, 6));
        calendarCard.setBackground(ThemePalette.BG_CARD);
        calendarCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)
        ));

        JPanel dayHeaders = new JPanel(new GridLayout(1, 7, 6, 6));
        dayHeaders.setOpaque(false);
        DayOfWeek[] days = {
                DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY
        };
        for (DayOfWeek dow : days) {
            JLabel lbl = new JLabel(dow.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).toUpperCase(), SwingConstants.CENTER);
            lbl.setFont(ThemePalette.FONT_BODY_BOLD);
            lbl.setForeground(ThemePalette.TEXT_MUTED);
            dayHeaders.add(lbl);
        }

        gridPanel.setOpaque(false);
        calendarCard.add(dayHeaders, BorderLayout.NORTH);
        calendarCard.add(gridPanel, BorderLayout.CENTER);
        add(calendarCard, BorderLayout.CENTER);

        // Right-hand day details card
        JPanel side = new JPanel(new BorderLayout(0, 8));
        side.setPreferredSize(new Dimension(280, 0));
        side.setBackground(ThemePalette.BG_CARD);
        side.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemePalette.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)
        ));

        selectedDateLabel.setFont(ThemePalette.FONT_SUBTITLE);
        selectedDateLabel.setForeground(ThemePalette.TEXT_PRIMARY);
        side.add(selectedDateLabel, BorderLayout.NORTH);

        JList<String> list = new JList<>(dayDetailsModel);
        list.setFont(ThemePalette.FONT_BODY);
        list.setFixedCellHeight(32);
        side.add(new JScrollPane(list), BorderLayout.CENTER);

        add(side, BorderLayout.EAST);
    }

    public void refreshData() {
        monthHeaderLabel.setText(
                displayedMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + displayedMonth.getYear()
        );

        monthMap = new HashMap<>();
        try {
            List<Reminder> items = controller.getReminderService().getRemindersForMonth(
                    currentUser.getId(),
                    displayedMonth.getYear(),
                    displayedMonth.getMonthValue()
            );
            for (Reminder r : items) {
                LocalDate d = r.getDueDateTime().toLocalDate();
                monthMap.computeIfAbsent(d, k -> new ArrayList<>()).add(r);
            }
        } catch (Exception ex) {
            dayDetailsModel.clear();
            dayDetailsModel.addElement("Error loading month: " + ex.getMessage());
        }

        rebuildGrid();
        updateSelectedDayPanel();
    }

    private void rebuildGrid() {
        gridPanel.removeAll();

        LocalDate firstOfMonth = displayedMonth.atDay(1);
        int startOffset = firstOfMonth.getDayOfWeek().getValue() % 7; // Sunday = 0
        int daysInMonth = displayedMonth.lengthOfMonth();

        for (int i = 0; i < startOffset; i++) {
            JPanel blank = new JPanel();
            blank.setBackground(new Color(248, 250, 252));
            gridPanel.add(blank);
        }

        LocalDate today = LocalDate.now();
        for (int day = 1; day <= daysInMonth; day++) {
            LocalDate cellDate = displayedMonth.atDay(day);
            List<Reminder> dayTasks = monthMap.getOrDefault(cellDate, List.of());

            JPanel cell = new JPanel();
            cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
            cell.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            boolean isSelected = cellDate.equals(selectedDate);
            boolean isToday = cellDate.equals(today);

            cell.setBackground(isSelected ? new Color(232, 240, 254) : Color.WHITE);
            Color borderColor = isSelected ? ThemePalette.PRIMARY : (isToday ? ThemePalette.WARNING : ThemePalette.BORDER_LIGHT);
            cell.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(borderColor, isSelected || isToday ? 2 : 1),
                    BorderFactory.createEmptyBorder(4, 6, 4, 6)
            ));

            JLabel dayNum = new JLabel(String.valueOf(day));
            dayNum.setFont(isToday ? ThemePalette.FONT_BODY_BOLD : ThemePalette.FONT_SMALL);
            dayNum.setForeground(isToday ? ThemePalette.PRIMARY : ThemePalette.TEXT_PRIMARY);
            cell.add(dayNum);
            cell.add(Box.createVerticalStrut(2));

            int shown = 0;
            for (Reminder r : dayTasks) {
                if (shown >= 3) {
                    JLabel more = new JLabel("+" + (dayTasks.size() - 3) + " more");
                    more.setFont(new java.awt.Font("Segoe UI", java.awt.Font.ITALIC, 11));
                    more.setForeground(ThemePalette.TEXT_MUTED);
                    cell.add(more);
                    break;
                }
                JLabel badge = new JLabel("• " + r.getTaskName());
                badge.setFont(new java.awt.Font("Segoe UI", java.awt.Font.PLAIN, 11));
                badge.setForeground(colorForCategory(r.getCategory(), r.getStatus()));
                cell.add(badge);
                shown++;
            }

            cell.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    selectedDate = cellDate;
                    rebuildGrid();
                    updateSelectedDayPanel();
                }
            });

            gridPanel.add(cell);
        }

        int totalCells = startOffset + daysInMonth;
        int remainder = (7 - (totalCells % 7)) % 7;
        for (int i = 0; i < remainder; i++) {
            JPanel blank = new JPanel();
            blank.setBackground(new Color(248, 250, 252));
            gridPanel.add(blank);
        }

        gridPanel.revalidate();
        gridPanel.repaint();
    }

    private void updateSelectedDayPanel() {
        selectedDateLabel.setText("Tasks on " + selectedDate.format(DateTimeUtil.DATE_FMT));
        dayDetailsModel.clear();
        List<Reminder> tasks = monthMap.getOrDefault(selectedDate, List.of());
        if (tasks.isEmpty()) {
            dayDetailsModel.addElement("No tasks scheduled on this date.");
        } else {
            for (Reminder r : tasks) {
                dayDetailsModel.addElement(String.format(
                        "%s | %s [%s] (%s)",
                        DateTimeUtil.formatDueTime12h(r.getDueDateTime()),
                        r.getTaskName(),
                        r.getCategory().getDisplayName(),
                        r.getStatus().getDisplayName()
                ));
            }
        }
    }

    private Color colorForCategory(TaskCategory cat, TaskStatus status) {
        if (status == TaskStatus.COMPLETED) {
            return ThemePalette.SUCCESS;
        }
        if (status == TaskStatus.OVERDUE) {
            return ThemePalette.DANGER;
        }
        return switch (cat) {
            case EXAMINATION -> ThemePalette.DANGER;
            case PROJECT -> ThemePalette.PURPLE;
            case ASSIGNMENT -> ThemePalette.PRIMARY;
            case COLLEGE_EVENT, SEMINAR -> ThemePalette.INFO;
            default -> ThemePalette.WARNING;
        };
    }
}

package com.college.reminder.demo;

import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.ScheduleStatus;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.model.TaskStatus;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight local file-backed repository for SimpleReminderApp so users can
 * add, edit, delete, complete, and persist reminders (Assignments, Projects, Events, etc.)
 * without requiring a running MySQL server.
 */
public class SimpleReminderStore {

    private final Path storageFile;
    private final Map<Long, Reminder> reminders = new ConcurrentHashMap<>();
    private final AtomicLong nextReminderId = new AtomicLong(1);
    private final AtomicLong nextScheduleId = new AtomicLong(1);

    public SimpleReminderStore() {
        this(Paths.get(System.getProperty("user.home"), ".college-reminder", "simple_reminders.dat"));
    }

    public SimpleReminderStore(Path storageFile) {
        this.storageFile = storageFile;
        load();
    }

    public synchronized Reminder save(Reminder reminder) {
        if (reminder.getId() <= 0) {
            reminder.setId(nextReminderId.getAndIncrement());
        } else {
            nextReminderId.updateAndGet(cur -> Math.max(cur, reminder.getId() + 1));
        }

        for (ReminderSchedule s : reminder.getSchedules()) {
            s.setReminderId(reminder.getId());
            if (s.getId() <= 0) {
                s.setId(nextScheduleId.getAndIncrement());
            } else {
                nextScheduleId.updateAndGet(cur -> Math.max(cur, s.getId() + 1));
            }
        }
        reminders.put(reminder.getId(), reminder);
        persist();
        return reminder;
    }

    public synchronized void delete(long reminderId) {
        reminders.remove(reminderId);
        persist();
    }

    public synchronized void markCompleted(long reminderId) {
        Reminder r = reminders.get(reminderId);
        if (r != null) {
            r.setStatus(TaskStatus.COMPLETED);
            for (ReminderSchedule s : r.getSchedules()) {
                if (s.getStatus() == ScheduleStatus.PENDING || s.getStatus() == ScheduleStatus.SNOOZED) {
                    s.setStatus(ScheduleStatus.CANCELLED);
                }
            }
            persist();
        }
    }

    public synchronized boolean markScheduleTriggeredAtomically(long scheduleId, LocalDateTime triggeredAt) {
        for (Reminder r : reminders.values()) {
            for (ReminderSchedule s : r.getSchedules()) {
                if (s.getId() == scheduleId) {
                    if (s.getStatus() == ScheduleStatus.PENDING || s.getStatus() == ScheduleStatus.SNOOZED) {
                        s.setStatus(ScheduleStatus.TRIGGERED);
                        s.setLastTriggeredAt(triggeredAt);
                        s.setSnoozedUntil(null);
                        persist();
                        return true;
                    }
                    return false;
                }
            }
        }
        return false;
    }

    public synchronized void updateScheduleStatus(long scheduleId, ScheduleStatus status) {
        for (Reminder r : reminders.values()) {
            for (ReminderSchedule s : r.getSchedules()) {
                if (s.getId() == scheduleId) {
                    s.setStatus(status);
                    persist();
                    return;
                }
            }
        }
    }

    public synchronized void snoozeSchedule(long scheduleId, LocalDateTime snoozeUntil) {
        for (Reminder r : reminders.values()) {
            for (ReminderSchedule s : r.getSchedules()) {
                if (s.getId() == scheduleId) {
                    s.setStatus(ScheduleStatus.SNOOZED);
                    s.setSnoozedUntil(snoozeUntil);
                    persist();
                    return;
                }
            }
        }
    }

    public synchronized List<Reminder> getAllRemindersSorted() {
        List<Reminder> list = new ArrayList<>(reminders.values());
        list.sort(Comparator.comparing(Reminder::getDueDateTime).thenComparingLong(Reminder::getId));
        return list;
    }

    public synchronized List<ReminderTask> getActiveQueueTasks() {
        List<ReminderTask> tasks = new ArrayList<>();
        for (Reminder r : reminders.values()) {
            if (r.getStatus() == TaskStatus.COMPLETED) {
                continue;
            }
            for (ReminderSchedule s : r.getSchedules()) {
                if (s.getStatus() == ScheduleStatus.PENDING || s.getStatus() == ScheduleStatus.SNOOZED) {
                    tasks.add(ReminderTask.from(r, s));
                }
            }
        }
        return tasks;
    }

    public synchronized Reminder findById(long reminderId) {
        return reminders.get(reminderId);
    }

    private void load() {
        reminders.clear();
        if (!Files.exists(storageFile)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(storageFile, StandardCharsets.UTF_8);
            for (String line : lines) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\\|", -1);
                if ("R".equals(parts[0]) && parts.length >= 9) {
                    Reminder r = new Reminder();
                    r.setId(Long.parseLong(parts[1]));
                    r.setUserId(1L);
                    r.setTaskName(decode(parts[2]));
                    r.setSubjectName(decode(parts[3]));
                    r.setCategory(TaskCategory.fromString(parts[4]));
                    r.setPriorityLevel(PriorityLevel.fromString(parts[5]));
                    r.setDueDateTime(LocalDateTime.parse(parts[6]));
                    r.setStatus(TaskStatus.fromString(parts[7]));
                    r.setTaskDescription(decode(parts[8]));
                    reminders.put(r.getId(), r);
                    nextReminderId.updateAndGet(cur -> Math.max(cur, r.getId() + 1));
                } else if ("S".equals(parts[0]) && parts.length >= 7) {
                    long reminderId = Long.parseLong(parts[2]);
                    Reminder parent = reminders.get(reminderId);
                    if (parent != null) {
                        ReminderSchedule s = new ReminderSchedule();
                        s.setId(Long.parseLong(parts[1]));
                        s.setReminderId(reminderId);
                        s.setTriggerDateTime(LocalDateTime.parse(parts[3]));
                        s.setOffsetMinutes(Integer.parseInt(parts[4]));
                        s.setLabel(decode(parts[5]));
                        s.setStatus(ScheduleStatus.fromString(parts[6]));
                        if (parts.length >= 8 && !parts[7].isBlank()) {
                            s.setSnoozedUntil(LocalDateTime.parse(parts[7]));
                        }
                        parent.getSchedules().add(s);
                        nextScheduleId.updateAndGet(cur -> Math.max(cur, s.getId() + 1));
                    }
                }
            }
        } catch (Exception ignored) {
            // Start cleanly if file is unreadable
        }
    }

    private void persist() {
        try {
            if (storageFile.getParent() != null) {
                Files.createDirectories(storageFile.getParent());
            }
            List<String> lines = new ArrayList<>();
            lines.add("# SimpleReminderStore v1");
            for (Reminder r : getAllRemindersSorted()) {
                lines.add(String.join("|",
                        "R",
                        String.valueOf(r.getId()),
                        encode(r.getTaskName()),
                        encode(r.getSubjectName()),
                        r.getCategory().name(),
                        r.getPriorityLevel().name(),
                        r.getDueDateTime().toString(),
                        r.getStatus().name(),
                        encode(r.getTaskDescription())
                ));
                for (ReminderSchedule s : r.getSchedules()) {
                    lines.add(String.join("|",
                            "S",
                            String.valueOf(s.getId()),
                            String.valueOf(r.getId()),
                            s.getTriggerDateTime().toString(),
                            String.valueOf(s.getOffsetMinutes()),
                            encode(s.getLabel()),
                            s.getStatus().name(),
                            s.getSnoozedUntil() != null ? s.getSnoozedUntil().toString() : ""
                    ));
                }
            }
            Files.write(storageFile, lines, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static String encode(String s) {
        if (s == null) {
            return "";
        }
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String b64) {
        if (b64 == null || b64.isEmpty()) {
            return "";
        }
        return new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
    }
}

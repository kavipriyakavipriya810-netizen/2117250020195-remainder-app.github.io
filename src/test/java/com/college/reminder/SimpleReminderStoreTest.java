package com.college.reminder;

import com.college.reminder.demo.SimpleReminderStore;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.ScheduleStatus;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.model.TaskStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleReminderStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void addsEditsAndPersistsEventsAssignmentsAndProjects(@TempDir Path dir) {
        Path file = dir.resolve("reminders.dat");
        SimpleReminderStore store = new SimpleReminderStore(file);

        LocalDateTime due1 = LocalDateTime.of(2026, 12, 15, 10, 0);
        Reminder assignment = new Reminder();
        assignment.setTaskName("Java Assignment");
        assignment.setSubjectName("CS301");
        assignment.setCategory(TaskCategory.ASSIGNMENT);
        assignment.setPriorityLevel(PriorityLevel.HIGH);
        assignment.setDueDateTime(due1);
        assignment.setStatus(TaskStatus.PENDING);
        ReminderSchedule s1 = new ReminderSchedule(due1, 0, "At due time");
        s1.setStatus(ScheduleStatus.PENDING);
        assignment.setSchedules(List.of(s1));

        Reminder saved = store.save(assignment);
        assertTrue(saved.getId() > 0);

        // Edit date, time, and category -> Project
        LocalDateTime editedDue = LocalDateTime.of(2026, 12, 16, 14, 30);
        saved.setCategory(TaskCategory.PROJECT);
        saved.setDueDateTime(editedDue);
        saved.getSchedules().get(0).setTriggerDateTime(editedDue);
        store.save(saved);

        // Reload from disk and verify edited values persisted
        SimpleReminderStore reloaded = new SimpleReminderStore(file);
        Reminder loaded = reloaded.findById(saved.getId());
        assertEquals(TaskCategory.PROJECT, loaded.getCategory());
        assertEquals(editedDue, loaded.getDueDateTime());

        // Trigger atomically once and prevent duplicate trigger
        long schedId = loaded.getSchedules().get(0).getId();
        assertTrue(reloaded.markScheduleTriggeredAtomically(schedId, LocalDateTime.now()));
        assertFalse(reloaded.markScheduleTriggeredAtomically(schedId, LocalDateTime.now()));
    }
}

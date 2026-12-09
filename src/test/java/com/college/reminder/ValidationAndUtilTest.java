package com.college.reminder;

import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.util.DateTimeUtil;
import com.college.reminder.util.PasswordUtil;
import com.college.reminder.util.ValidationUtil;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidationAndUtilTest {

    @Test
    void passwordHashingAndVerificationWorks() {
        String hash = PasswordUtil.hashPassword("CollegePass#2026");
        assertTrue(PasswordUtil.verifyPassword("CollegePass#2026", hash));
        assertFalse(PasswordUtil.verifyPassword("WrongPassword", hash));
    }

    @Test
    void parses24hAnd12hTimesAndRejectsInvalidDates() {
        assertEquals(LocalTime.of(10, 0), DateTimeUtil.parseTime("10:00"));
        assertEquals(LocalTime.of(14, 30), DateTimeUtil.parseTime("02:30 PM"));
        assertThrows(IllegalArgumentException.class, () -> DateTimeUtil.parseDate("15/12/2026"));
    }

    @Test
    void rejectsReminderWithEmptyFieldsOrPostDeadlineAlert() {
        Reminder r = new Reminder();
        r.setTaskName("");
        r.setSubjectName("OS");
        r.setCategory(TaskCategory.ASSIGNMENT);
        r.setPriorityLevel(PriorityLevel.HIGH);
        LocalDateTime due = LocalDateTime.of(2026, 12, 15, 10, 0);
        r.setDueDateTime(due);
        r.setSchedules(List.of(new ReminderSchedule(due.minusMinutes(30), 30, "30 min before")));

        assertThrows(IllegalArgumentException.class, () -> ValidationUtil.validateReminder(r));

        r.setTaskName("Lab 4");
        r.setSchedules(List.of(new ReminderSchedule(due.plusMinutes(10), 0, "After due")));
        assertThrows(IllegalArgumentException.class, () -> ValidationUtil.validateReminder(r));
    }
}

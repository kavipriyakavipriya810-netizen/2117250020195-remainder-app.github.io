package com.college.reminder;

import com.college.reminder.dao.ReminderDao;
import com.college.reminder.dao.UserDao;
import com.college.reminder.database.DatabaseConnectionManager;
import com.college.reminder.database.DatabaseInitializer;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.model.TaskStatus;
import com.college.reminder.model.User;
import com.college.reminder.util.PasswordUtil;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live MySQL + JDBC integration test.
 * Runs automatically when a MySQL instance is reachable; skips cleanly otherwise.
 */
class DatabaseIntegrationTest {

    @Test
    void verifiesJdbcPersistenceAndCompletionTransactionWhenMySqlIsAvailable() {
        DatabaseConnectionManager cm = DatabaseConnectionManager.getInstance();
        DatabaseInitializer initializer = new DatabaseInitializer(cm);
        boolean dbAvailable;
        try {
            initializer.initializeDatabase();
            dbAvailable = (cm.testConnection() == null);
        } catch (Exception ex) {
            dbAvailable = false;
        }
        Assumptions.assumeTrue(dbAvailable, "Skipping live MySQL test: MySQL server is not reachable.");

        UserDao userDao = new UserDao(cm);
        ReminderDao reminderDao = new ReminderDao(cm);

        String testUsername = "test_student_" + UUID.randomUUID().toString().substring(0, 8);
        User u = new User();
        u.setUsername(testUsername);
        u.setFullName("Integration Test Student");
        u.setEmail(testUsername + "@college.edu");
        u.setPasswordHash(PasswordUtil.hashPassword("Secret@123"));
        User savedUser = userDao.createUser(u);
        assertTrue(savedUser.getId() > 0);

        LocalDateTime due = LocalDateTime.now().plusDays(2).withSecond(0).withNano(0);
        Reminder r = new Reminder();
        r.setUserId(savedUser.getId());
        r.setTaskName("Java Assignment");
        r.setTaskDescription("JDBC + Swing test");
        r.setCategory(TaskCategory.ASSIGNMENT);
        r.setSubjectName("CS301");
        r.setDueDateTime(due);
        r.setPriorityLevel(PriorityLevel.HIGH);
        r.setStatus(TaskStatus.PENDING);
        r.setSchedules(List.of(
                new ReminderSchedule(due.minusMinutes(60), 60, "1 hour before"),
                new ReminderSchedule(due.minusMinutes(30), 30, "30 min before"),
                new ReminderSchedule(due.minusMinutes(15), 15, "15 min before")
        ));

        Reminder created = reminderDao.createReminderWithSchedules(r);
        assertTrue(created.getId() > 0);
        assertEquals(3, created.getSchedules().size());

        reminderDao.markAsCompleted(created.getId(), savedUser.getId(), "Verified via JUnit");
        Reminder loaded = reminderDao.findById(created.getId(), savedUser.getId()).orElseThrow();
        assertEquals(TaskStatus.COMPLETED, loaded.getStatus());

        // Cleanup test user (cascades reminders, schedules, completed_tasks)
        reminderDao.deleteReminder(created.getId(), savedUser.getId());
    }
}

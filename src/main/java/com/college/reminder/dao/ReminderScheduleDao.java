package com.college.reminder.dao;

import com.college.reminder.database.DatabaseConnectionManager;
import com.college.reminder.database.DatabaseException;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.ScheduleStatus;
import com.college.reminder.model.TaskCategory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC DAO for reminder_schedules used by the PriorityQueue scheduler and Dashboard.
 */
public class ReminderScheduleDao {

    private final DatabaseConnectionManager connectionManager;

    public ReminderScheduleDao(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    /**
     * Loads all active PENDING or SNOOZED schedules for incomplete reminders belonging to a user.
     */
    public List<ReminderTask> findActiveQueueTasksForUser(long userId) {
        String sql = "SELECT s.id AS schedule_id, s.reminder_id, r.user_id, r.task_name, r.task_description, "
                + "r.category, r.subject_name, r.due_datetime, r.priority_level, s.label, s.status, "
                + "COALESCE(CASE WHEN s.status = 'SNOOZED' THEN s.snoozed_until END, s.trigger_datetime) AS effective_trigger "
                + "FROM reminder_schedules s "
                + "JOIN reminders r ON s.reminder_id = r.id "
                + "WHERE r.user_id = ? AND r.status <> 'COMPLETED' AND s.status IN ('PENDING', 'SNOOZED') "
                + "ORDER BY effective_trigger ASC";
        return queryReminderTasks(sql, userId);
    }

    /**
     * Loads active schedules falling on today's date (for Dashboard Today's Reminders panel).
     */
    public List<ReminderTask> findTodaySchedulesForUser(long userId) {
        LocalDate today = LocalDate.now();
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();

        String sql = "SELECT s.id AS schedule_id, s.reminder_id, r.user_id, r.task_name, r.task_description, "
                + "r.category, r.subject_name, r.due_datetime, r.priority_level, s.label, s.status, "
                + "COALESCE(CASE WHEN s.status = 'SNOOZED' THEN s.snoozed_until END, s.trigger_datetime) AS effective_trigger "
                + "FROM reminder_schedules s "
                + "JOIN reminders r ON s.reminder_id = r.id "
                + "WHERE r.user_id = ? AND r.status <> 'COMPLETED' AND s.status IN ('PENDING', 'SNOOZED', 'TRIGGERED') "
                + "AND COALESCE(CASE WHEN s.status = 'SNOOZED' THEN s.snoozed_until END, s.trigger_datetime) >= ? "
                + "AND COALESCE(CASE WHEN s.status = 'SNOOZED' THEN s.snoozed_until END, s.trigger_datetime) < ? "
                + "ORDER BY effective_trigger ASC";

        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setTimestamp(2, Timestamp.valueOf(start));
            ps.setTimestamp(3, Timestamp.valueOf(end));
            try (ResultSet rs = ps.executeQuery()) {
                List<ReminderTask> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapTaskRow(rs));
                }
                return list;
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("loading today's reminders", ex);
        }
    }

    /**
     * Atomically marks a schedule as TRIGGERED only if it is currently PENDING or SNOOZED.
     * Prevents duplicate notifications even across concurrent checks or restarts.
     */
    public boolean markTriggeredAtomically(long scheduleId, LocalDateTime triggeredAt) {
        String sql = "UPDATE reminder_schedules "
                + "SET status = 'TRIGGERED', last_triggered_at = ?, snoozed_until = NULL "
                + "WHERE id = ? AND status IN ('PENDING', 'SNOOZED')";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(triggeredAt));
            ps.setLong(2, scheduleId);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("marking schedule triggered", ex);
        }
    }

    public void snoozeSchedule(long scheduleId, LocalDateTime snoozeUntil) {
        String sql = "UPDATE reminder_schedules SET status = 'SNOOZED', snoozed_until = ? WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(snoozeUntil));
            ps.setLong(2, scheduleId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("snoozing reminder schedule", ex);
        }
    }

    public void updateScheduleStatus(long scheduleId, ScheduleStatus status) {
        String sql = "UPDATE reminder_schedules SET status = ? WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setLong(2, scheduleId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("updating schedule status", ex);
        }
    }

    private List<ReminderTask> queryReminderTasks(String sql, long userId) {
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<ReminderTask> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapTaskRow(rs));
                }
                return list;
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("loading scheduled tasks", ex);
        }
    }

    private ReminderTask mapTaskRow(ResultSet rs) throws SQLException {
        return new ReminderTask(
                rs.getLong("schedule_id"),
                rs.getLong("reminder_id"),
                rs.getLong("user_id"),
                rs.getString("task_name"),
                rs.getString("task_description"),
                TaskCategory.fromString(rs.getString("category")),
                rs.getString("subject_name"),
                rs.getTimestamp("due_datetime").toLocalDateTime(),
                rs.getTimestamp("effective_trigger").toLocalDateTime(),
                PriorityLevel.fromString(rs.getString("priority_level")),
                rs.getString("label"),
                "SNOOZED".equalsIgnoreCase(rs.getString("status"))
        );
    }
}

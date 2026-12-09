package com.college.reminder.dao;

import com.college.reminder.database.DatabaseConnectionManager;
import com.college.reminder.database.DatabaseException;
import com.college.reminder.model.DashboardStats;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.Reminder;
import com.college.reminder.model.ReminderSchedule;
import com.college.reminder.model.ScheduleStatus;
import com.college.reminder.model.TaskCategory;
import com.college.reminder.model.TaskStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * JDBC DAO for reminders, schedules synchronization, search/filter/sort,
 * transactional task completion, and dashboard statistics.
 */
public class ReminderDao {

    private final DatabaseConnectionManager connectionManager;

    public ReminderDao(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public Reminder createReminderWithSchedules(Reminder reminder) {
        return connectionManager.executeInTransaction("creating reminder", conn -> {
            String insertReminderSql = "INSERT INTO reminders "
                    + "(user_id, task_name, task_description, category, subject_name, due_datetime, priority_level, status) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertReminderSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, reminder.getUserId());
                ps.setString(2, reminder.getTaskName().trim());
                ps.setString(3, reminder.getTaskDescription() != null ? reminder.getTaskDescription().trim() : "");
                ps.setString(4, reminder.getCategory().name());
                ps.setString(5, reminder.getSubjectName().trim());
                ps.setTimestamp(6, Timestamp.valueOf(reminder.getDueDateTime()));
                ps.setString(7, reminder.getPriorityLevel().name());
                ps.setString(8, reminder.getStatus().name());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        reminder.setId(keys.getLong(1));
                    }
                }
            }

            insertSchedules(conn, reminder.getId(), reminder.getSchedules());
            return reminder;
        });
    }

    public Reminder updateReminderWithSchedules(Reminder reminder) {
        return connectionManager.executeInTransaction("updating reminder", conn -> {
            String updateSql = "UPDATE reminders SET task_name = ?, task_description = ?, category = ?, "
                    + "subject_name = ?, due_datetime = ?, priority_level = ?, status = ? "
                    + "WHERE id = ? AND user_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, reminder.getTaskName().trim());
                ps.setString(2, reminder.getTaskDescription() != null ? reminder.getTaskDescription().trim() : "");
                ps.setString(3, reminder.getCategory().name());
                ps.setString(4, reminder.getSubjectName().trim());
                ps.setTimestamp(5, Timestamp.valueOf(reminder.getDueDateTime()));
                ps.setString(6, reminder.getPriorityLevel().name());
                ps.setString(7, reminder.getStatus().name());
                ps.setLong(8, reminder.getId());
                ps.setLong(9, reminder.getUserId());
                int affected = ps.executeUpdate();
                if (affected == 0) {
                    throw new DatabaseException(
                            DatabaseException.ErrorKind.QUERY_FAILED,
                            "Reminder not found or does not belong to current user."
                    );
                }
            }

            // Replace pending/future schedules while preserving already triggered history if desired,
            // or clean replacement for clean rescheduling on edit.
            String deleteSchedulesSql = "DELETE FROM reminder_schedules WHERE reminder_id = ? AND status IN ('PENDING', 'SNOOZED')";
            try (PreparedStatement ps = conn.prepareStatement(deleteSchedulesSql)) {
                ps.setLong(1, reminder.getId());
                ps.executeUpdate();
            }

            insertSchedules(conn, reminder.getId(), reminder.getSchedules());
            return reminder;
        });
    }

    public void deleteReminder(long reminderId, long userId) {
        String sql = "DELETE FROM reminders WHERE id = ? AND user_id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, reminderId);
            ps.setLong(2, userId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("deleting reminder", ex);
        }
    }

    public boolean existsDuplicate(long userId, String taskName, String subjectName, LocalDateTime dueDateTime, Long excludeId) {
        StringBuilder sql = new StringBuilder(
                "SELECT 1 FROM reminders WHERE user_id = ? AND LOWER(task_name) = LOWER(?) "
                        + "AND LOWER(subject_name) = LOWER(?) AND due_datetime = ?"
        );
        if (excludeId != null) {
            sql.append(" AND id <> ?");
        }
        sql.append(" LIMIT 1");
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setLong(1, userId);
            ps.setString(2, taskName.trim());
            ps.setString(3, subjectName.trim());
            ps.setTimestamp(4, Timestamp.valueOf(dueDateTime));
            if (excludeId != null) {
                ps.setLong(5, excludeId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("checking duplicate reminder", ex);
        }
    }

    public Optional<Reminder> findById(long reminderId, long userId) {
        String sql = "SELECT id, user_id, task_name, task_description, category, subject_name, "
                + "due_datetime, priority_level, status, created_at, updated_at "
                + "FROM reminders WHERE id = ? AND user_id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, reminderId);
            ps.setLong(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                Reminder reminder = mapReminderRow(rs);
                reminder.setSchedules(findSchedulesForReminder(conn, reminder.getId()));
                return Optional.of(reminder);
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("finding reminder by id", ex);
        }
    }

    public List<Reminder> findFiltered(
            long userId,
            String searchQuery,
            TaskCategory categoryFilter,
            TaskStatus statusFilter,
            boolean sortAscending
    ) {
        refreshOverdueStatuses(userId);

        StringBuilder sql = new StringBuilder(
                "SELECT id, user_id, task_name, task_description, category, subject_name, "
                        + "due_datetime, priority_level, status, created_at, updated_at "
                        + "FROM reminders WHERE user_id = ?"
        );
        List<Object> params = new ArrayList<>();
        params.add(userId);

        if (searchQuery != null && !searchQuery.isBlank()) {
            sql.append(" AND (LOWER(task_name) LIKE ? OR LOWER(subject_name) LIKE ? OR LOWER(task_description) LIKE ?)");
            String like = "%" + searchQuery.trim().toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (categoryFilter != null) {
            sql.append(" AND category = ?");
            params.add(categoryFilter.name());
        }
        if (statusFilter != null) {
            sql.append(" AND status = ?");
            params.add(statusFilter.name());
        }

        sql.append(" ORDER BY due_datetime ").append(sortAscending ? "ASC" : "DESC").append(", id ASC");

        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                Object param = params.get(i);
                if (param instanceof Long l) {
                    ps.setLong(i + 1, l);
                } else {
                    ps.setString(i + 1, String.valueOf(param));
                }
            }

            Map<Long, Reminder> map = new LinkedHashMap<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Reminder r = mapReminderRow(rs);
                    map.put(r.getId(), r);
                }
            }

            if (!map.isEmpty()) {
                attachSchedulesBatch(conn, map);
            }
            return new ArrayList<>(map.values());
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("listing reminders", ex);
        }
    }

    public List<Reminder> findForMonth(long userId, int year, int month) {
        refreshOverdueStatuses(userId);
        LocalDate start = LocalDate.of(year, month, 1);
        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = start.plusMonths(1).atStartOfDay();

        String sql = "SELECT id, user_id, task_name, task_description, category, subject_name, "
                + "due_datetime, priority_level, status, created_at, updated_at "
                + "FROM reminders WHERE user_id = ? AND due_datetime >= ? AND due_datetime < ? "
                + "ORDER BY due_datetime ASC";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setTimestamp(2, Timestamp.valueOf(from));
            ps.setTimestamp(3, Timestamp.valueOf(to));
            List<Reminder> list = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapReminderRow(rs));
                }
            }
            return list;
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("loading calendar reminders", ex);
        }
    }

    public void markAsCompleted(long reminderId, long userId, String completionNotes) {
        connectionManager.executeInTransaction("marking reminder completed", conn -> {
            String selectSql = "SELECT id, user_id, task_name, category, subject_name, due_datetime, status "
                    + "FROM reminders WHERE id = ? AND user_id = ? FOR UPDATE";
            String taskName;
            String category;
            String subjectName;
            Timestamp dueTs;
            String currentStatus;

            try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                ps.setLong(1, reminderId);
                ps.setLong(2, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new DatabaseException(DatabaseException.ErrorKind.QUERY_FAILED, "Reminder not found.");
                    }
                    taskName = rs.getString("task_name");
                    category = rs.getString("category");
                    subjectName = rs.getString("subject_name");
                    dueTs = rs.getTimestamp("due_datetime");
                    currentStatus = rs.getString("status");
                }
            }

            if ("COMPLETED".equalsIgnoreCase(currentStatus)) {
                return null;
            }

            String updateReminderSql = "UPDATE reminders SET status = 'COMPLETED' WHERE id = ? AND user_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateReminderSql)) {
                ps.setLong(1, reminderId);
                ps.setLong(2, userId);
                ps.executeUpdate();
            }

            String cancelSchedulesSql = "UPDATE reminder_schedules SET status = 'CANCELLED' "
                    + "WHERE reminder_id = ? AND status IN ('PENDING', 'SNOOZED')";
            try (PreparedStatement ps = conn.prepareStatement(cancelSchedulesSql)) {
                ps.setLong(1, reminderId);
                ps.executeUpdate();
            }

            String insertCompletedSql = "INSERT INTO completed_tasks "
                    + "(reminder_id, user_id, task_name, category, subject_name, due_datetime, completed_at, completion_notes) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE completed_at = VALUES(completed_at), completion_notes = VALUES(completion_notes)";
            try (PreparedStatement ps = conn.prepareStatement(insertCompletedSql)) {
                ps.setLong(1, reminderId);
                ps.setLong(2, userId);
                ps.setString(3, taskName);
                ps.setString(4, category);
                ps.setString(5, subjectName);
                ps.setTimestamp(6, dueTs);
                ps.setTimestamp(7, Timestamp.valueOf(LocalDateTime.now()));
                ps.setString(8, completionNotes != null ? completionNotes : "Completed via desktop app");
                ps.executeUpdate();
            }
            return null;
        });
    }

    public DashboardStats getDashboardStats(long userId) {
        refreshOverdueStatuses(userId);
        String sql = "SELECT "
                + "COUNT(*) AS total_count, "
                + "COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_count, "
                + "COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS completed_count, "
                + "COALESCE(SUM(CASE WHEN status = 'OVERDUE' THEN 1 ELSE 0 END), 0) AS overdue_count "
                + "FROM reminders WHERE user_id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new DashboardStats(
                            rs.getInt("total_count"),
                            rs.getInt("pending_count"),
                            rs.getInt("completed_count"),
                            rs.getInt("overdue_count")
                    );
                }
                return new DashboardStats();
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("loading dashboard statistics", ex);
        }
    }

    public int refreshOverdueStatuses(long userId) {
        String sql = "UPDATE reminders SET status = 'OVERDUE' "
                + "WHERE user_id = ? AND status = 'PENDING' AND due_datetime < ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            return ps.executeUpdate();
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("updating overdue tasks", ex);
        }
    }

    private void insertSchedules(Connection conn, long reminderId, List<ReminderSchedule> schedules) throws SQLException {
        if (schedules == null || schedules.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO reminder_schedules "
                + "(reminder_id, trigger_datetime, offset_minutes, label, status, snoozed_until) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (ReminderSchedule schedule : schedules) {
                schedule.setReminderId(reminderId);
                ps.setLong(1, reminderId);
                ps.setTimestamp(2, Timestamp.valueOf(schedule.getTriggerDateTime()));
                ps.setInt(3, schedule.getOffsetMinutes());
                ps.setString(4, schedule.getLabel() != null ? schedule.getLabel() : "Reminder");
                ps.setString(5, schedule.getStatus().name());
                if (schedule.getSnoozedUntil() != null) {
                    ps.setTimestamp(6, Timestamp.valueOf(schedule.getSnoozedUntil()));
                } else {
                    ps.setNull(6, java.sql.Types.TIMESTAMP);
                }
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        schedule.setId(keys.getLong(1));
                    }
                }
            }
        }
    }

    private List<ReminderSchedule> findSchedulesForReminder(Connection conn, long reminderId) throws SQLException {
        String sql = "SELECT id, reminder_id, trigger_datetime, offset_minutes, label, status, snoozed_until, last_triggered_at "
                + "FROM reminder_schedules WHERE reminder_id = ? ORDER BY trigger_datetime ASC";
        List<ReminderSchedule> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, reminderId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapScheduleRow(rs));
                }
            }
        }
        return list;
    }

    private void attachSchedulesBatch(Connection conn, Map<Long, Reminder> remindersById) throws SQLException {
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < remindersById.size(); i++) {
            if (i > 0) {
                placeholders.append(',');
            }
            placeholders.append('?');
        }
        String sql = "SELECT id, reminder_id, trigger_datetime, offset_minutes, label, status, snoozed_until, last_triggered_at "
                + "FROM reminder_schedules WHERE reminder_id IN (" + placeholders + ") ORDER BY trigger_datetime ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int idx = 1;
            for (Long id : remindersById.keySet()) {
                ps.setLong(idx++, id);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ReminderSchedule schedule = mapScheduleRow(rs);
                    Reminder parent = remindersById.get(schedule.getReminderId());
                    if (parent != null) {
                        parent.getSchedules().add(schedule);
                    }
                }
            }
        }
    }

    private Reminder mapReminderRow(ResultSet rs) throws SQLException {
        Reminder r = new Reminder();
        r.setId(rs.getLong("id"));
        r.setUserId(rs.getLong("user_id"));
        r.setTaskName(rs.getString("task_name"));
        r.setTaskDescription(rs.getString("task_description"));
        r.setCategory(TaskCategory.fromString(rs.getString("category")));
        r.setSubjectName(rs.getString("subject_name"));
        Timestamp due = rs.getTimestamp("due_datetime");
        if (due != null) {
            r.setDueDateTime(due.toLocalDateTime());
        }
        r.setPriorityLevel(PriorityLevel.fromString(rs.getString("priority_level")));
        r.setStatus(TaskStatus.fromString(rs.getString("status")));
        Timestamp created = rs.getTimestamp("created_at");
        Timestamp updated = rs.getTimestamp("updated_at");
        if (created != null) {
            r.setCreatedAt(created.toLocalDateTime());
        }
        if (updated != null) {
            r.setUpdatedAt(updated.toLocalDateTime());
        }
        return r;
    }

    private ReminderSchedule mapScheduleRow(ResultSet rs) throws SQLException {
        ReminderSchedule s = new ReminderSchedule();
        s.setId(rs.getLong("id"));
        s.setReminderId(rs.getLong("reminder_id"));
        Timestamp trig = rs.getTimestamp("trigger_datetime");
        if (trig != null) {
            s.setTriggerDateTime(trig.toLocalDateTime());
        }
        s.setOffsetMinutes(rs.getInt("offset_minutes"));
        s.setLabel(rs.getString("label"));
        s.setStatus(ScheduleStatus.fromString(rs.getString("status")));
        Timestamp snoozed = rs.getTimestamp("snoozed_until");
        if (snoozed != null) {
            s.setSnoozedUntil(snoozed.toLocalDateTime());
        }
        Timestamp lastTrig = rs.getTimestamp("last_triggered_at");
        if (lastTrig != null) {
            s.setLastTriggeredAt(lastTrig.toLocalDateTime());
        }
        return s;
    }
}

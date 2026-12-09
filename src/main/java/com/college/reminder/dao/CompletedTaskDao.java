package com.college.reminder.dao;

import com.college.reminder.database.DatabaseConnectionManager;
import com.college.reminder.database.DatabaseException;
import com.college.reminder.model.CompletedTask;
import com.college.reminder.model.TaskCategory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC DAO for completed_tasks table.
 */
public class CompletedTaskDao {

    private final DatabaseConnectionManager connectionManager;

    public CompletedTaskDao(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public List<CompletedTask> findByUser(long userId) {
        String sql = "SELECT id, reminder_id, user_id, task_name, category, subject_name, due_datetime, completed_at, completion_notes "
                + "FROM completed_tasks WHERE user_id = ? ORDER BY completed_at DESC";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            List<CompletedTask> list = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    CompletedTask task = new CompletedTask();
                    task.setId(rs.getLong("id"));
                    task.setReminderId(rs.getLong("reminder_id"));
                    task.setUserId(rs.getLong("user_id"));
                    task.setTaskName(rs.getString("task_name"));
                    task.setCategory(TaskCategory.fromString(rs.getString("category")));
                    task.setSubjectName(rs.getString("subject_name"));
                    Timestamp due = rs.getTimestamp("due_datetime");
                    if (due != null) {
                        task.setDueDateTime(due.toLocalDateTime());
                    }
                    Timestamp comp = rs.getTimestamp("completed_at");
                    if (comp != null) {
                        task.setCompletedAt(comp.toLocalDateTime());
                    }
                    task.setCompletionNotes(rs.getString("completion_notes"));
                    list.add(task);
                }
            }
            return list;
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("loading completed tasks", ex);
        }
    }
}

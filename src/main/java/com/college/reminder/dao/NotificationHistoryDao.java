package com.college.reminder.dao;

import com.college.reminder.database.DatabaseConnectionManager;
import com.college.reminder.database.DatabaseException;
import com.college.reminder.model.NotificationAction;
import com.college.reminder.model.NotificationHistory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC DAO for notification_history table.
 */
public class NotificationHistoryDao {

    private final DatabaseConnectionManager connectionManager;

    public NotificationHistoryDao(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public NotificationHistory record(NotificationHistory entry) {
        String sql = "INSERT INTO notification_history "
                + "(reminder_id, schedule_id, user_id, task_name, notification_message, notified_at, "
                + "desktop_shown, hardware_sent, hardware_ack, action_taken) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, entry.getReminderId());
            if (entry.getScheduleId() != null) {
                ps.setLong(2, entry.getScheduleId());
            } else {
                ps.setNull(2, Types.BIGINT);
            }
            ps.setLong(3, entry.getUserId());
            ps.setString(4, entry.getTaskName());
            ps.setString(5, entry.getNotificationMessage());
            ps.setTimestamp(6, Timestamp.valueOf(
                    entry.getNotifiedAt() != null ? entry.getNotifiedAt() : LocalDateTime.now()
            ));
            ps.setBoolean(7, entry.isDesktopShown());
            ps.setBoolean(8, entry.isHardwareSent());
            ps.setBoolean(9, entry.isHardwareAck());
            ps.setString(10, entry.getActionTaken().name());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    entry.setId(keys.getLong(1));
                }
            }
            return entry;
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("recording notification history", ex);
        }
    }

    public void updateAction(long historyId, NotificationAction action) {
        String sql = "UPDATE notification_history SET action_taken = ? WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, action.name());
            ps.setLong(2, historyId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("updating notification action", ex);
        }
    }

    public void updateHardwareAck(long historyId, boolean ack) {
        String sql = "UPDATE notification_history SET hardware_ack = ? WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, ack);
            ps.setLong(2, historyId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("updating hardware acknowledgement", ex);
        }
    }

    public List<NotificationHistory> findRecentByUser(long userId, int limit) {
        String sql = "SELECT id, reminder_id, schedule_id, user_id, task_name, notification_message, "
                + "notified_at, desktop_shown, hardware_sent, hardware_ack, action_taken "
                + "FROM notification_history WHERE user_id = ? ORDER BY notified_at DESC LIMIT ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setInt(2, limit);
            List<NotificationHistory> list = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    NotificationHistory h = new NotificationHistory();
                    h.setId(rs.getLong("id"));
                    h.setReminderId(rs.getLong("reminder_id"));
                    long sched = rs.getLong("schedule_id");
                    h.setScheduleId(rs.wasNull() ? null : sched);
                    h.setUserId(rs.getLong("user_id"));
                    h.setTaskName(rs.getString("task_name"));
                    h.setNotificationMessage(rs.getString("notification_message"));
                    Timestamp ts = rs.getTimestamp("notified_at");
                    if (ts != null) {
                        h.setNotifiedAt(ts.toLocalDateTime());
                    }
                    h.setDesktopShown(rs.getBoolean("desktop_shown"));
                    h.setHardwareSent(rs.getBoolean("hardware_sent"));
                    h.setHardwareAck(rs.getBoolean("hardware_ack"));
                    h.setActionTaken(NotificationAction.fromString(rs.getString("action_taken")));
                    list.add(h);
                }
            }
            return list;
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("loading notification history", ex);
        }
    }
}

package com.college.reminder.dao;

import com.college.reminder.database.DatabaseConnectionManager;
import com.college.reminder.database.DatabaseException;
import com.college.reminder.model.ApplicationSettings;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * JDBC DAO for application_settings table.
 */
public class ApplicationSettingsDao {

    private final DatabaseConnectionManager connectionManager;

    public ApplicationSettingsDao(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public ApplicationSettings findOrCreateByUserId(long userId) {
        String sql = "SELECT id, user_id, buzzer_enabled, desktop_notifications_enabled, default_intervals, "
                + "serial_port, baud_rate, buzzer_duration_ms, buzzer_repeat_count, auto_connect_hardware "
                + "FROM application_settings WHERE user_id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("loading application settings", ex);
        }

        ApplicationSettings defaults = new ApplicationSettings(userId);
        return save(defaults);
    }

    public ApplicationSettings save(ApplicationSettings settings) {
        String sql = "INSERT INTO application_settings "
                + "(user_id, buzzer_enabled, desktop_notifications_enabled, default_intervals, "
                + "serial_port, baud_rate, buzzer_duration_ms, buzzer_repeat_count, auto_connect_hardware) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE "
                + "buzzer_enabled = VALUES(buzzer_enabled), "
                + "desktop_notifications_enabled = VALUES(desktop_notifications_enabled), "
                + "default_intervals = VALUES(default_intervals), "
                + "serial_port = VALUES(serial_port), "
                + "baud_rate = VALUES(baud_rate), "
                + "buzzer_duration_ms = VALUES(buzzer_duration_ms), "
                + "buzzer_repeat_count = VALUES(buzzer_repeat_count), "
                + "auto_connect_hardware = VALUES(auto_connect_hardware)";

        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, settings.getUserId());
            ps.setBoolean(2, settings.isBuzzerEnabled());
            ps.setBoolean(3, settings.isDesktopNotificationsEnabled());
            ps.setString(4, settings.getDefaultIntervals());
            ps.setString(5, settings.getSerialPort());
            ps.setInt(6, settings.getBaudRate());
            ps.setInt(7, settings.getBuzzerDurationMs());
            ps.setInt(8, settings.getBuzzerRepeatCount());
            ps.setBoolean(9, settings.isAutoConnectHardware());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    settings.setId(keys.getLong(1));
                }
            }
            return settings;
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("saving application settings", ex);
        }
    }

    private ApplicationSettings mapRow(ResultSet rs) throws SQLException {
        ApplicationSettings s = new ApplicationSettings(rs.getLong("user_id"));
        s.setId(rs.getLong("id"));
        s.setBuzzerEnabled(rs.getBoolean("buzzer_enabled"));
        s.setDesktopNotificationsEnabled(rs.getBoolean("desktop_notifications_enabled"));
        s.setDefaultIntervals(rs.getString("default_intervals"));
        s.setSerialPort(rs.getString("serial_port"));
        s.setBaudRate(rs.getInt("baud_rate"));
        s.setBuzzerDurationMs(rs.getInt("buzzer_duration_ms"));
        s.setBuzzerRepeatCount(rs.getInt("buzzer_repeat_count"));
        s.setAutoConnectHardware(rs.getBoolean("auto_connect_hardware"));
        return s;
    }
}

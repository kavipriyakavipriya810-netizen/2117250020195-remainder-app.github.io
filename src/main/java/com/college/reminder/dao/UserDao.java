package com.college.reminder.dao;

import com.college.reminder.database.DatabaseConnectionManager;
import com.college.reminder.database.DatabaseException;
import com.college.reminder.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.Optional;

/**
 * JDBC DAO for users table.
 */
public class UserDao {

    private final DatabaseConnectionManager connectionManager;

    public UserDao(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public Optional<User> findByUsername(String username) {
        String sql = "SELECT id, username, full_name, email, password_hash, created_at, updated_at "
                + "FROM users WHERE username = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("finding user by username", ex);
        }
    }

    public boolean existsByUsername(String username) {
        String sql = "SELECT 1 FROM users WHERE username = ? LIMIT 1";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("checking username availability", ex);
        }
    }

    public User createUser(User user) {
        String sql = "INSERT INTO users (username, full_name, email, password_hash) VALUES (?, ?, ?, ?)";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getUsername().trim());
            ps.setString(2, user.getFullName().trim());
            ps.setString(3, user.getEmail() != null && !user.getEmail().isBlank() ? user.getEmail().trim() : null);
            ps.setString(4, user.getPasswordHash());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    user.setId(keys.getLong(1));
                }
            }
            return user;
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("creating user", ex);
        }
    }

    private User mapRow(ResultSet rs) throws SQLException {
        User user = new User();
        user.setId(rs.getLong("id"));
        user.setUsername(rs.getString("username"));
        user.setFullName(rs.getString("full_name"));
        user.setEmail(rs.getString("email"));
        user.setPasswordHash(rs.getString("password_hash"));
        Timestamp created = rs.getTimestamp("created_at");
        Timestamp updated = rs.getTimestamp("updated_at");
        if (created != null) {
            user.setCreatedAt(created.toLocalDateTime());
        }
        if (updated != null) {
            user.setUpdatedAt(updated.toLocalDateTime());
        }
        return user;
    }
}

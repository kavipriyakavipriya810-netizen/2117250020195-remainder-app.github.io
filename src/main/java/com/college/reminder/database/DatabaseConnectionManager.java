package com.college.reminder.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Central JDBC connection provider with explicit driver verification,
 * connection testing, and transaction helpers.
 */
public class DatabaseConnectionManager {

    private static DatabaseConnectionManager instance;
    private final DatabaseConfig config;

    private DatabaseConnectionManager() {
        this.config = new DatabaseConfig();
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new DatabaseException(
                    DatabaseException.ErrorKind.CONNECTION_FAILED,
                    "MySQL JDBC driver (com.mysql.cj.jdbc.Driver) not found on classpath.",
                    e
            );
        }
    }

    public static synchronized DatabaseConnectionManager getInstance() {
        if (instance == null) {
            instance = new DatabaseConnectionManager();
        }
        return instance;
    }

    public DatabaseConfig getConfig() {
        return config;
    }

    /**
     * Opens a new JDBC connection to the configured database.
     */
    public Connection getConnection() throws SQLException {
        DriverManager.setLoginTimeout(5);
        return DriverManager.getConnection(
                config.getJdbcUrl(),
                config.getUsername(),
                config.getPassword()
        );
    }

    /**
     * Opens a connection to the MySQL server root URL (without selecting a database).
     */
    public Connection getServerConnection() throws SQLException {
        DriverManager.setLoginTimeout(5);
        return DriverManager.getConnection(
                config.getServerJdbcUrl(),
                config.getUsername(),
                config.getPassword()
        );
    }

    /**
     * Verifies whether MySQL is reachable and credentials are valid.
     *
     * @return null if healthy, or a descriptive error message if connection fails
     */
    public String testConnection() {
        try (Connection conn = getConnection()) {
            if (conn != null && conn.isValid(3)) {
                return null;
            }
            return "MySQL connection returned an invalid handle.";
        } catch (SQLException ex) {
            DatabaseException wrapped = DatabaseException.fromSqlException("connection test", ex);
            return wrapped.getMessage();
        }
    }

    @FunctionalInterface
    public interface SqlTransactionCallback<T> {
        T execute(Connection conn) throws SQLException;
    }

    /**
     * Executes work inside a JDBC transaction, committing on success and rolling back on failure.
     */
    public <T> T executeInTransaction(String operationName, SqlTransactionCallback<T> callback) {
        try (Connection conn = getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                T result = callback.execute(conn);
                conn.commit();
                return result;
            } catch (SQLException ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                throw DatabaseException.fromSqlException(operationName, ex);
            } catch (RuntimeException ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                throw ex;
            } finally {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException(operationName, ex);
        }
    }
}

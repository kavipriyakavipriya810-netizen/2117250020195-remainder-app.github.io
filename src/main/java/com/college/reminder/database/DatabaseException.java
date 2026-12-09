package com.college.reminder.database;

import java.sql.SQLException;

/**
 * Domain exception wrapping JDBC and database initialization failures
 * with user-friendly diagnostic context.
 */
public class DatabaseException extends RuntimeException {

    private final ErrorKind errorKind;

    public enum ErrorKind {
        CONNECTION_FAILED,
        AUTHENTICATION_FAILED,
        DUPLICATE_RECORD,
        CONSTRAINT_VIOLATION,
        QUERY_FAILED
    }

    public DatabaseException(ErrorKind errorKind, String message, Throwable cause) {
        super(message, cause);
        this.errorKind = errorKind;
    }

    public DatabaseException(ErrorKind errorKind, String message) {
        super(message);
        this.errorKind = errorKind;
    }

    public ErrorKind getErrorKind() {
        return errorKind;
    }

    public static DatabaseException fromSqlException(String operation, SQLException ex) {
        int errorCode = ex.getErrorCode();
        String sqlState = ex.getSQLState();
        if (errorCode == 1045 || "28000".equals(sqlState)) {
            return new DatabaseException(
                    ErrorKind.AUTHENTICATION_FAILED,
                    "Invalid MySQL username or password during " + operation + ".",
                    ex
            );
        }
        if (errorCode == 1062 || "23000".equals(sqlState)) {
            if (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("duplicate")) {
                return new DatabaseException(
                        ErrorKind.DUPLICATE_RECORD,
                        "Duplicate record detected during " + operation + ".",
                        ex
                );
            }
            return new DatabaseException(
                    ErrorKind.CONSTRAINT_VIOLATION,
                    "Database constraint violation during " + operation + ": " + ex.getMessage(),
                    ex
            );
        }
        if (sqlState != null && sqlState.startsWith("08")) {
            return new DatabaseException(
                    ErrorKind.CONNECTION_FAILED,
                    "Unable to reach MySQL server during " + operation + ". Verify MySQL is running.",
                    ex
            );
        }
        return new DatabaseException(
                ErrorKind.QUERY_FAILED,
                "Database error during " + operation + ": " + ex.getMessage(),
                ex
        );
    }
}

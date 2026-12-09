package com.college.reminder.database;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Automatically creates the college_reminder_db database and all required tables
 * using schema.sql if they do not already exist.
 */
public class DatabaseInitializer {

    private final DatabaseConnectionManager connectionManager;

    public DatabaseInitializer(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public void initializeDatabase() {
        String dbName = connectionManager.getConfig().getDatabaseName();
        if (!dbName.matches("[a-zA-Z0-9_]+")) {
            throw new DatabaseException(
                    DatabaseException.ErrorKind.QUERY_FAILED,
                    "Invalid database name: " + dbName
            );
        }

        try (Connection serverConn = connectionManager.getServerConnection();
             Statement stmt = serverConn.createStatement()) {
            stmt.executeUpdate(
                    "CREATE DATABASE IF NOT EXISTS `" + dbName + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
            );
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("database creation", ex);
        }

        String rawSql = loadSchemaSql();
        List<String> statements = splitSqlStatements(rawSql, dbName);

        try (Connection conn = connectionManager.getConnection();
             Statement stmt = conn.createStatement()) {
            for (String sql : statements) {
                if (!sql.isBlank()) {
                    stmt.execute(sql);
                }
            }
        } catch (SQLException ex) {
            throw DatabaseException.fromSqlException("schema initialization", ex);
        }
    }

    private String loadSchemaSql() {
        try (InputStream in = DatabaseInitializer.class.getClassLoader().getResourceAsStream("schema.sql")) {
            if (in != null) {
                return readAll(in);
            }
        } catch (IOException ignored) {
        }

        Path diskSchema = Paths.get("database", "schema.sql");
        if (Files.exists(diskSchema)) {
            try {
                return Files.readString(diskSchema, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new DatabaseException(
                        DatabaseException.ErrorKind.QUERY_FAILED,
                        "Failed to read schema file at " + diskSchema.toAbsolutePath(),
                        e
                );
            }
        }

        throw new DatabaseException(
                DatabaseException.ErrorKind.QUERY_FAILED,
                "Could not locate schema.sql in classpath resources or database/schema.sql."
        );
    }

    private String readAll(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private List<String> splitSqlStatements(String rawSql, String targetDbName) {
        StringBuilder cleaned = new StringBuilder();
        for (String line : rawSql.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("--") || trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.toUpperCase().startsWith("CREATE DATABASE")
                    || trimmed.toUpperCase().startsWith("USE ")) {
                continue;
            }
            cleaned.append(line).append('\n');
        }

        List<String> statements = new ArrayList<>();
        for (String part : cleaned.toString().split(";")) {
            String s = part.trim();
            if (!s.isEmpty()) {
                statements.add(s.replace("college_reminder_db", targetDbName));
            }
        }
        return statements;
    }
}

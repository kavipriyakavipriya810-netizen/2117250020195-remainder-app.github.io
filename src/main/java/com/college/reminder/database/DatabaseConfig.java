package com.college.reminder.database;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Holds MySQL JDBC connection settings loaded from classpath application.properties,
 * user-level override file (~/.college-reminder/db.properties), and environment variables.
 */
public class DatabaseConfig {

    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = 3306;
    private static final String DEFAULT_DB_NAME = "college_reminder_db";
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_PASSWORD = "";

    private static final Path USER_OVERRIDE_FILE =
            Paths.get(System.getProperty("user.home"), ".college-reminder", "db.properties");

    private String host;
    private int port;
    private String databaseName;
    private String username;
    private String password;
    private boolean useSsl;
    private boolean allowPublicKeyRetrieval;

    public DatabaseConfig() {
        load();
    }

    public DatabaseConfig(String host, int port, String databaseName, String username, String password) {
        this.host = host;
        this.port = port;
        this.databaseName = databaseName;
        this.username = username;
        this.password = password;
        this.useSsl = false;
        this.allowPublicKeyRetrieval = true;
    }

    public final void load() {
        Properties props = new Properties();
        try (InputStream in = DatabaseConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException ignored) {
            // Fall back to defaults below
        }

        if (Files.exists(USER_OVERRIDE_FILE)) {
            try (InputStream in = Files.newInputStream(USER_OVERRIDE_FILE)) {
                props.load(in);
            } catch (IOException ignored) {
                // Ignore corrupted override file
            }
        }

        this.host = getEnvOrProp("SCR_DB_HOST", props.getProperty("db.host", DEFAULT_HOST));
        this.port = parseIntSafe(getEnvOrProp("SCR_DB_PORT", props.getProperty("db.port", String.valueOf(DEFAULT_PORT))), DEFAULT_PORT);
        this.databaseName = getEnvOrProp("SCR_DB_NAME", props.getProperty("db.name", DEFAULT_DB_NAME));
        this.username = getEnvOrProp("SCR_DB_USER", props.getProperty("db.user", DEFAULT_USER));
        this.password = getEnvOrProp("SCR_DB_PASSWORD", props.getProperty("db.password", DEFAULT_PASSWORD));
        this.useSsl = Boolean.parseBoolean(props.getProperty("db.useSSL", "false"));
        this.allowPublicKeyRetrieval = Boolean.parseBoolean(props.getProperty("db.allowPublicKeyRetrieval", "true"));
    }

    public void saveUserOverride() throws IOException {
        Files.createDirectories(USER_OVERRIDE_FILE.getParent());
        Properties props = new Properties();
        props.setProperty("db.host", host);
        props.setProperty("db.port", String.valueOf(port));
        props.setProperty("db.name", databaseName);
        props.setProperty("db.user", username);
        props.setProperty("db.password", password != null ? password : "");
        props.setProperty("db.useSSL", String.valueOf(useSsl));
        props.setProperty("db.allowPublicKeyRetrieval", String.valueOf(allowPublicKeyRetrieval));
        try (OutputStream out = Files.newOutputStream(USER_OVERRIDE_FILE)) {
            props.store(out, "Smart College Reminder System - Database Configuration");
        }
    }

    public String getJdbcUrl() {
        return String.format(
                "jdbc:mysql://%s:%d/%s?useSSL=%s&allowPublicKeyRetrieval=%s&serverTimezone=UTC&createDatabaseIfNotExist=true",
                host, port, databaseName, useSsl, allowPublicKeyRetrieval
        );
    }

    public String getServerJdbcUrl() {
        return String.format(
                "jdbc:mysql://%s:%d/?useSSL=%s&allowPublicKeyRetrieval=%s&serverTimezone=UTC",
                host, port, useSsl, allowPublicKeyRetrieval
        );
    }

    private String getEnvOrProp(String envKey, String fallback) {
        String env = System.getenv(envKey);
        return (env != null && !env.isBlank()) ? env.trim() : fallback;
    }

    private int parseIntSafe(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    public void setDatabaseName(String databaseName) {
        this.databaseName = databaseName;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public boolean isUseSsl() {
        return useSsl;
    }

    public void setUseSsl(boolean useSsl) {
        this.useSsl = useSsl;
    }

    public boolean isAllowPublicKeyRetrieval() {
        return allowPublicKeyRetrieval;
    }

    public void setAllowPublicKeyRetrieval(boolean allowPublicKeyRetrieval) {
        this.allowPublicKeyRetrieval = allowPublicKeyRetrieval;
    }
}

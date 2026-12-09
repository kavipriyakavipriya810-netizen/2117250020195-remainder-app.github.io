-- =============================================================================
-- Smart College Reminder System - MySQL Database Schema
-- Database: college_reminder_db
-- =============================================================================

CREATE DATABASE IF NOT EXISTS college_reminder_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE college_reminder_db;

-- 1. Users table
CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(150) NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_users_username (username)
) ENGINE=InnoDB;

-- 2. Reminders (tasks/deadlines) table
CREATE TABLE IF NOT EXISTS reminders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    task_name VARCHAR(150) NOT NULL,
    task_description TEXT NULL,
    category ENUM(
        'ASSIGNMENT',
        'PROJECT',
        'EXAMINATION',
        'COLLEGE_EVENT',
        'RECORD_SUBMISSION',
        'SEMINAR',
        'OTHER'
    ) NOT NULL DEFAULT 'ASSIGNMENT',
    subject_name VARCHAR(120) NOT NULL,
    due_datetime DATETIME NOT NULL,
    priority_level ENUM('LOW', 'MEDIUM', 'HIGH', 'CRITICAL') NOT NULL DEFAULT 'MEDIUM',
    status ENUM('PENDING', 'COMPLETED', 'OVERDUE') NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_reminders_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uq_user_task_due UNIQUE (user_id, task_name, subject_name, due_datetime),
    INDEX idx_reminders_user_status_due (user_id, status, due_datetime),
    INDEX idx_reminders_category (category)
) ENGINE=InnoDB;

-- 3. Reminder schedules table (supports multiple reminder times per task)
CREATE TABLE IF NOT EXISTS reminder_schedules (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    reminder_id BIGINT NOT NULL,
    trigger_datetime DATETIME NOT NULL,
    offset_minutes INT NOT NULL DEFAULT 0,
    label VARCHAR(80) NOT NULL,
    status ENUM('PENDING', 'TRIGGERED', 'SNOOZED', 'DISMISSED', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
    snoozed_until DATETIME NULL,
    last_triggered_at DATETIME NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_schedules_reminder FOREIGN KEY (reminder_id) REFERENCES reminders(id) ON DELETE CASCADE,
    INDEX idx_schedules_pending_trigger (status, trigger_datetime),
    INDEX idx_schedules_reminder (reminder_id)
) ENGINE=InnoDB;

-- 4. Completed tasks table
CREATE TABLE IF NOT EXISTS completed_tasks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    reminder_id BIGINT NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    task_name VARCHAR(150) NOT NULL,
    category VARCHAR(40) NOT NULL,
    subject_name VARCHAR(120) NOT NULL,
    due_datetime DATETIME NOT NULL,
    completed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completion_notes VARCHAR(255) NULL,
    CONSTRAINT fk_completed_reminder FOREIGN KEY (reminder_id) REFERENCES reminders(id) ON DELETE CASCADE,
    CONSTRAINT fk_completed_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_completed_user_date (user_id, completed_at)
) ENGINE=InnoDB;

-- 5. Application settings table
CREATE TABLE IF NOT EXISTS application_settings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    buzzer_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    desktop_notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    default_intervals VARCHAR(100) NOT NULL DEFAULT '60,30,15',
    serial_port VARCHAR(64) NOT NULL DEFAULT '',
    baud_rate INT NOT NULL DEFAULT 115200,
    buzzer_duration_ms INT NOT NULL DEFAULT 2000,
    buzzer_repeat_count INT NOT NULL DEFAULT 2,
    auto_connect_hardware BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_settings_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 6. Notification history table
CREATE TABLE IF NOT EXISTS notification_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    reminder_id BIGINT NOT NULL,
    schedule_id BIGINT NULL,
    user_id BIGINT NOT NULL,
    task_name VARCHAR(150) NOT NULL,
    notification_message VARCHAR(255) NOT NULL,
    notified_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    desktop_shown BOOLEAN NOT NULL DEFAULT FALSE,
    hardware_sent BOOLEAN NOT NULL DEFAULT FALSE,
    hardware_ack BOOLEAN NOT NULL DEFAULT FALSE,
    action_taken ENUM('NONE', 'SNOOZED', 'DISMISSED', 'COMPLETED') NOT NULL DEFAULT 'NONE',
    CONSTRAINT fk_history_reminder FOREIGN KEY (reminder_id) REFERENCES reminders(id) ON DELETE CASCADE,
    CONSTRAINT fk_history_schedule FOREIGN KEY (schedule_id) REFERENCES reminder_schedules(id) ON DELETE SET NULL,
    CONSTRAINT fk_history_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_history_user_time (user_id, notified_at)
) ENGINE=InnoDB;

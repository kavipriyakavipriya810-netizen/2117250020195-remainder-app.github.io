-- Quick MySQL User Setup Script (Optional)
-- Run this as MySQL root if you prefer a dedicated application user instead of root.

CREATE DATABASE IF NOT EXISTS college_reminder_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'reminder_app'@'localhost' IDENTIFIED BY 'Reminder@123';
GRANT ALL PRIVILEGES ON college_reminder_db.* TO 'reminder_app'@'localhost';
FLUSH PRIVILEGES;

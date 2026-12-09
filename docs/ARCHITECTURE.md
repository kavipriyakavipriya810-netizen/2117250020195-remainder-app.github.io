# System Architecture & Serial Protocol

## 1. Layered Architecture

- **`model`**: Pure domain entities (`User`, `Reminder`, `ReminderSchedule`, `ReminderTask`, `ReminderTaskComparator`, `CompletedTask`, `ApplicationSettings`, `NotificationHistory`, `DashboardStats`, enums).
- **`database`**: JDBC connection management (`DatabaseConfig`, `DatabaseConnectionManager` with transaction support, `DatabaseInitializer`, `DatabaseException`).
- **`dao`**: `PreparedStatement`-based JDBC repositories (`UserDao`, `ReminderDao`, `ReminderScheduleDao`, `CompletedTaskDao`, `ApplicationSettingsDao`, `NotificationHistoryDao`).
- **`scheduler`**: `ReminderScheduler` using `java.util.PriorityQueue<ReminderTask>` + `ScheduledExecutorService` to evaluate due alerts off the Swing EDT.
- **`hardware`**: `Esp32SerialManager` (`jSerialComm`) + `SerialProtocol` for USB serial framing, COM port enumeration, ACK waiting, and auto-reconnection.
- **`service`**: Business logic (`AuthService`, `ReminderService`, `SettingsService`, `NotificationService`).
- **`controller`**: `AppController` wiring services, scheduler, serial manager, and Swing frames.
- **`view`**: Swing UI (`LoginFrame`, `MainFrame`, `DashboardPanel`, `AddReminderPanel`, `ManageRemindersPanel`, `CalendarPanel`, `SettingsPanel`, `ReminderNotificationDialog`, `DatabaseConfigDialog`).

---

## 2. PriorityQueue Scheduling Flow

1. On sign-in, `ReminderScheduler.startForUser(userId)` queries `reminder_schedules` joined with `reminders` for all `PENDING` and `SNOOZED` alerts belonging to incomplete tasks.
2. Each alert is wrapped in a `ReminderTask` and inserted into `PriorityQueue<ReminderTask>` ordered by `ReminderTaskComparator`:
   - Earliest `triggerDateTime` first
   - Higher `PriorityLevel` (`CRITICAL` > `HIGH` > `MEDIUM` > `LOW`)
   - Earlier `dueDateTime`
   - `scheduleId`
3. Every 5 seconds, `ScheduledExecutorService` inspects `queue.peek()` without blocking the Swing EDT.
4. Due tasks are atomically claimed in MySQL via `UPDATE reminder_schedules SET status = 'TRIGGERED' WHERE id = ? AND status IN ('PENDING', 'SNOOZED')` so duplicates never occur.
5. `NotificationService` sends `REMIND|...` to ESP32 (if connected), persists `notification_history`, and invokes `SwingUtilities.invokeLater(...)` to present `ReminderNotificationDialog`.

---

## 3. Serial Protocol Specification (115200 bps, `\n` terminated)

### Desktop -> ESP32
- `PING` -> Health check
- `STATUS` -> Query uptime, detected I2C LCD address, buzzer state
- `CLEAR` -> Stop active buzzer and return LCD to standby
- `BUZZ|<durationMs>|<repeatCount>` -> Sound active buzzer
- `LCD|<line1>|<line2>` -> Print 16-char lines on LCD rows 0 and 1
- `REMIND|<scheduleId>|<line1>|<line2>|<buzzerOn>|<durationMs>|<repeatCount>` -> Display reminder on LCD and sound buzzer if enabled

### ESP32 -> Desktop
- `READY|ESP32_REMINDER|LCD=0x27` (or `0x3F`)
- `ACK|<COMMAND>|<DETAIL>`
- `STATUS|UPTIME=...,LCD=0x...,LCD_OK=...,BUZZER=...`
- `ERR|<COMMAND>|<REASON>`

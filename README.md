# College Reminder App

**Project Name:** College Reminder App  
**Register Number:** `21117250020195`  
**Repository:** `https://github.com/kavipriyakavipriya810-netizen/2117250020195-remainder-app.github.io`  
**GitHub Pages URL:** `https://kavipriyakavipriya810-netizen.github.io/2117250020195-remainder-app.github.io/`

A desktop **Smart College Reminder System** built with **Java 17**, **Java Swing (`FlatLaf`)**, **JDBC + MySQL**, **Java `PriorityQueue`**, **automatic laptop/system audio alerts**, and **ESP32 hardware integration (16x2 I2C LCD + Buzzer over USB Serial `jSerialComm`)**.

---

## Key Features

- **Reminder Management:** Add, edit, search, filter, sort, complete, and delete **Assignments**, **Projects**, **Examinations**, **College Events**, **Record Submissions**, **Seminars**, and **Other Important Tasks**.
- **`PriorityQueue` Scheduling:** Background `ScheduledExecutorService` manages a `PriorityQueue<ReminderTask>` ordered by earliest trigger time and priority rank (`CRITICAL` → `LOW`), prevents duplicate notifications, detects missed alerts, and supports multiple alert intervals per task (`1 hr`, `30 min`, `15 min`, `at deadline`, custom offsets/times) plus Snooze & Dismiss.
- **Automatic Laptop Sound Alerts:** `DesktopSoundPlayer` synthesizes 16-bit 44.1 kHz PCM chimes via `javax.sound.sampled` on a serialized audio worker thread with automatic `Toolkit.beep()` fallback.
- **ESP32 + 16x2 I2C LCD Integration:** Auto-detects serial ports (`COM4` by default at `115200` baud) using `jSerialComm`, displays active upcoming reminders (`NEXT: ...`) and due alerts (`DUE: ...`) on the 16x2 I2C LCD (`0x27` / `0x3F`, `SDA=GPIO21`, `SCL=GPIO22`), and supports optional buzzer alerts (`GPIO 25`).
- **Dual Persistence Modes:**
  - **Full App (`Main.java`):** Login/Registration (`BCrypt`), Dashboard KPIs, Academic Calendar, Settings, and MySQL 8 JDBC persistence (`college_reminder_db`).
  - **Standalone Manager (`SimpleReminderApp.java` / `run_simple_manager.cmd`):** Immediate desktop manager for adding/editing Date, Time, Events, Assignments, and Projects backed locally by `~/.college-reminder/simple_reminders.dat` without requiring MySQL.

---

## Architecture & Tech Stack

| Layer / Component | Technology / Implementation |
|---|---|
| **Language & Build** | Java 17, Apache Maven (`pom.xml`), JUnit 5 |
| **Desktop GUI** | Java Swing + FlatLaf 3.4.1 (`view/`), `SwingUtilities.invokeLater` |
| **Scheduling Engine** | `java.util.PriorityQueue<ReminderTask>` + `ReminderTaskComparator` + `ScheduledExecutorService` (`scheduler/`) |
| **Audio Alerts** | `javax.sound.sampled` PCM chime synthesizer + `Toolkit.beep()` fallback (`DesktopSoundPlayer`) |
| **Database & Security** | MySQL 8 + `mysql-connector-j` JDBC (`PreparedStatement`, transactions), `jbcrypt` (`database/`, `dao/`) |
| **Hardware Serial** | `jSerialComm` 2.11.0 (`Esp32SerialManager`, `SerialProtocol`) |
| **Microcontroller** | ESP32 DevKit V1 + `Wire` + `LiquidCrystal_I2C` (`firmware/`) |

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the layered package structure and serial protocol specification.

---

## Hardware Setup (ESP32 + 16x2 I2C LCD)

| Component | Pin | ESP32 DevKit V1 Pin | Notes |
|---|---|---|---|
| **16x2 I2C LCD** | `GND` | `GND` | Common ground |
| **16x2 I2C LCD** | `VCC` | `VIN` (5V) | 5V USB power for LCD backlight & contrast |
| **16x2 I2C LCD** | `SDA` | `GPIO 21` (D21) | I2C Data (`0x27` / `0x3F` auto-scanned) |
| **16x2 I2C LCD** | `SCL` | `GPIO 22` (D22) | I2C Clock |
| **Buzzer (optional)** | `+` / `I/O` | `GPIO 25` (D25) | Supports passive PWM `tone()` & active buzzers |
| **Buzzer (optional)** | `-` / `GND` | `GND` | Common ground |

- **Serial Port:** `COM4` at `115200` baud (auto-detected or selectable in UI).
- **Firmware Sketches:**
  - Full controller: [firmware/esp32_reminder_controller/esp32_reminder_controller.ino](firmware/esp32_reminder_controller/esp32_reminder_controller.ino)
  - Standalone I2C LCD demo + scanner: [firmware/esp32_lcd_demo/esp32_lcd_demo.ino](firmware/esp32_lcd_demo/esp32_lcd_demo.ino)
- Detailed wiring & Arduino IDE steps: [docs/HARDWARE_WIRING.md](docs/HARDWARE_WIRING.md).

---

## Database & Storage Details

1. **MySQL Schema (`college_reminder_db`):**
   - [database/schema.sql](database/schema.sql) (and bundled [src/main/resources/schema.sql](src/main/resources/schema.sql)) creates 6 tables: `users`, `reminders`, `reminder_schedules`, `completed_tasks`, `application_settings`, and `notification_history`.
   - [database/setup_user.sql](database/setup_user.sql) provides an optional MySQL user setup script.
   - Default connection settings are in [src/main/resources/application.properties](src/main/resources/application.properties); custom credentials saved via the Login screen's **Configure MySQL** button are stored outside the repo at `~/.college-reminder/db.properties`.
2. **Standalone Local Storage (`SimpleReminderApp`):**
   - Stored outside the repository at `~/.college-reminder/simple_reminders.dat`.
   - Both `simple_reminders.dat` and `db.properties` are excluded by [.gitignore](.gitignore) so personal data and credentials are never pushed to GitHub.

---

## How to Run the App

### 1. Run Standalone Manager (No MySQL Required)
Double-click `run_simple_manager.cmd` or run:
```powershell
mvn clean compile
.\run_simple_manager.cmd
```

### 2. Run Full MySQL + Java Swing Application
Ensure MySQL Server is running, then run:
```powershell
mvn clean test
mvn exec:java
```
Or package and run the executable JAR:
```powershell
mvn clean package
java -jar target/smart-college-reminder-system-1.0.0.jar
```

---

## Publishing to GitHub & GitHub Pages

1. Enable **GitHub Pages** in repository settings (`Settings -> Pages -> Deploy from a branch -> main / (root)`), which serves [index.html](index.html) at `https://kavipriyakavipriya810-netizen.github.io/2117250020195-remainder-app.github.io/`.
2. Push cleanly:
```powershell
git init
git branch -M main
git add .
git status
git commit -m "College Reminder App (Reg No: 21117250020195)"
git remote add origin https://github.com/kavipriyakavipriya810-netizen/2117250020195-remainder-app.github.io.git
git push -u origin main
```

# Hardware Wiring & Setup Guide

This guide matches your confirmed hardware components:
- **Controller:** ESP32 DevKit V1 (30-pin or 38-pin)
- **Display:** 16x2 Character LCD with PCF8574 I2C Backpack (4 pins: `GND`, `VCC`, `SDA`, `SCL`)
- **Alert Output:** 2-pin Passive Piezo Buzzer (driven with PWM `tone()` @ 2500 Hz on `GPIO 25`; also supports active buzzers via `BUZZMODE`)

---

## 1. Pin Connections Table

| Component | Component Pin | ESP32 DevKit V1 Pin | Notes |
|---|---|---|---|
| **16x2 I2C LCD** | `GND` | `GND` | Common ground |
| **16x2 I2C LCD** | `VCC` | `VIN` (5V) | 5V from USB powers LCD backlight and contrast properly |
| **16x2 I2C LCD** | `SDA` | `GPIO 21` (D21) | Default ESP32 hardware I2C SDA |
| **16x2 I2C LCD** | `SCL` | `GPIO 22` (D22) | Default ESP32 hardware I2C SCL |
| **Active Buzzer (2-pin)** | `+` (Longer leg) | `GPIO 25` (D25) | Driven HIGH on alert |
| **Active Buzzer (2-pin)** | `-` (Shorter leg) | `GND` | Common ground |
| **Active Buzzer (3-pin module)** | `VCC` | `3V3` | Or `VIN` if 5V-only module |
| **Active Buzzer (3-pin module)** | `GND` | `GND` | Common ground |
| **Active Buzzer (3-pin module)** | `I/O` / `S` / `SIG` | `GPIO 25` (D25) | If module is active-LOW, set `BUZZER_ACTIVE_HIGH = false` in `.ino` |

---

## 2. Step-by-Step Physical Wiring

1. **Unplug the ESP32 USB cable** from your PC before connecting jumper wires.
2. **Connect the 16x2 I2C LCD** using 4 female-to-female jumper wires:
   - `LCD GND` -> `ESP32 GND`
   - `LCD VCC` -> `ESP32 VIN`
   - `LCD SDA` -> `ESP32 GPIO 21 (D21)`
   - `LCD SCL` -> `ESP32 GPIO 22 (D22)`
3. **Connect the Active Buzzer**:
   - **2-pin buzzer:** `+` leg to `ESP32 GPIO 25 (D25)`, `-` leg to `ESP32 GND`.
   - **3-pin buzzer module:** `VCC` to `3V3`, `GND` to `GND`, `I/O` (or `S`) to `GPIO 25 (D25)`.
4. **Double-check polarity** (`VCC` to `VIN`/`3V3` and `GND` to `GND`) so there are no shorts.
5. **Connect the ESP32 to your PC** using a **data-capable Micro-USB / USB-C cable** (not a charge-only cable).

---

## 3. Arduino IDE Firmware Upload

1. Open **Arduino IDE**.
2. Install the ESP32 Board Package (if not already installed):
   - Go to **File -> Preferences -> Additional Boards Manager URLs**, add:
     `https://espressif.github.io/arduino-esp32/package_esp32_index.json`
   - Open **Tools -> Board -> Boards Manager**, search `esp32`, and install **esp32 by Espressif Systems**.
3. Install the LCD Library:
   - Open **Tools -> Manage Libraries...**
   - Search `LiquidCrystal I2C` and install **LiquidCrystal I2C by Frank de Brabander**.
4. Open `firmware/esp32_reminder_controller/esp32_reminder_controller.ino`.
5. Select **Tools -> Board -> ESP32 Arduino -> DOIT ESP32 DEVKIT V1** (or **ESP32 Dev Module**).
6. Select **Tools -> Port -> COMx** (the ESP32 port).
7. Click **Upload**. (If upload stalls on `Connecting...`, hold the **BOOT** button on the ESP32 for 1-2 seconds.)
8. **Close the Arduino Serial Monitor** after verifying `READY|ESP32_REMINDER|LCD=0x27` (or `0x3F`) — Windows only allows one program to open a COM port at a time.

---

## 4. LCD Contrast Tip

If the LCD backlight turns on but no letters appear:
- Turn the **blue potentiometer** on the back of the I2C backpack gently with a small Phillips screwdriver until `COLLEGE REMINDER` / `READY - STANDBY` becomes crisp.
- Note that the firmware automatically scans both `0x27` and `0x3F` I2C addresses on startup.

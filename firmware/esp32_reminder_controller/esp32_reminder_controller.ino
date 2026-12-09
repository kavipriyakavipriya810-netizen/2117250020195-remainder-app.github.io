/*
 * Smart College Reminder System - ESP32 Hardware Controller Firmware
 *
 * Target Board : ESP32 DevKit V1 (30-pin or 38-pin)
 * Display      : 16x2 Character LCD with I2C Backpack (PCF8574 @ 0x27 or 0x3F)
 * Buzzer       : Active Buzzer (GPIO 25)
 * Baud Rate    : 115200 bps
 *
 * Required Arduino Library:
 *   - LiquidCrystal I2C (by Frank de Brabander) via Arduino IDE Library Manager
 *
 * Serial Protocol (Newline-terminated ASCII frames):
 *   PING
 *   STATUS
 *   CLEAR
 *   BUZZ|<durationMs>|<repeatCount>
 *   LCD|<line1>|<line2>
 *   REMIND|<scheduleId>|<line1>|<line2>|<buzzerOn>|<durationMs>|<repeatCount>
 */

#include <Wire.h>
#include <LiquidCrystal_I2C.h>

// Hardware Pin Definitions (ESP32 DevKit V1)
static const int PIN_I2C_SDA = 21;
static const int PIN_I2C_SCL = 22;
static const int PIN_BUZZER  = 25;
static const int PIN_LED     = 2;

enum BuzzerMode {
    MODE_ACTIVE_HIGH = 0,
    MODE_ACTIVE_LOW  = 1,
    MODE_PASSIVE_TONE = 2
};

// Default to passive PWM tone (works for 2-pin piezo buzzers; switchable at runtime via BUZZMODE)
BuzzerMode buzzerMode = MODE_PASSIVE_TONE;
int buzzerToneFreqHz = 2500;

static const unsigned long SERIAL_BAUD = 115200;
static const unsigned long BUZZ_GAP_MS = 350;
static const size_t RX_BUFFER_MAX = 256;

LiquidCrystal_I2C* lcd = nullptr;
uint8_t detectedLcdAddress = 0x27;
bool lcdAvailable = false;

// Non-blocking buzzer state machine
bool buzzerSequenceActive = false;
bool buzzerPinOn = false;
bool pwmAttached = false;
unsigned long buzzerPhaseStartMs = 0;
unsigned long buzzerOnDurationMs = 2000;
int buzzerRemainingRepeats = 0;

// Serial input buffer
String rxBuffer = "";

void ensurePwmDetached() {
    if (pwmAttached) {
        ledcWriteTone(PIN_BUZZER, 0);
        ledcDetach(PIN_BUZZER);
        pwmAttached = false;
        pinMode(PIN_BUZZER, OUTPUT);
    }
}

void setBuzzerOutput(bool on) {
    buzzerPinOn = on;
    if (buzzerMode == MODE_PASSIVE_TONE) {
        if (on) {
            if (!pwmAttached) {
                pwmAttached = ledcAttach(PIN_BUZZER, buzzerToneFreqHz, 8);
            }
            if (pwmAttached) {
                ledcWriteTone(PIN_BUZZER, buzzerToneFreqHz);
            }
        } else {
            if (pwmAttached) {
                ledcWriteTone(PIN_BUZZER, 0);
            } else {
                digitalWrite(PIN_BUZZER, LOW);
            }
        }
    } else if (buzzerMode == MODE_ACTIVE_HIGH) {
        ensurePwmDetached();
        digitalWrite(PIN_BUZZER, on ? HIGH : LOW);
    } else {
        ensurePwmDetached();
        digitalWrite(PIN_BUZZER, on ? LOW : HIGH);
    }
    digitalWrite(PIN_LED, on ? HIGH : LOW);
}

uint8_t detectI2cLcdAddress() {
    uint8_t candidates[] = {0x27, 0x3F};
    for (uint8_t addr : candidates) {
        Wire.beginTransmission(addr);
        if (Wire.endTransmission() == 0) {
            lcdAvailable = true;
            return addr;
        }
    }
    // Fallback general I2C scan (PCF8574 0x20-0x27, PCF8574A 0x38-0x3F)
    for (uint8_t addr = 0x20; addr <= 0x3F; addr++) {
        Wire.beginTransmission(addr);
        if (Wire.endTransmission() == 0) {
            lcdAvailable = true;
            return addr;
        }
    }
    lcdAvailable = false;
    return 0x27;
}

bool ensureLcdInitialized() {
    if (lcdAvailable && lcd != nullptr) {
        return true;
    }
    detectedLcdAddress = detectI2cLcdAddress();
    if (!lcdAvailable) {
        return false;
    }
    if (lcd != nullptr) {
        delete lcd;
        lcd = nullptr;
    }
    lcd = new LiquidCrystal_I2C(detectedLcdAddress, 16, 2);
    lcd->init();
    Wire.begin(PIN_I2C_SDA, PIN_I2C_SCL);
    Wire.setClock(100000);
    lcd->begin(16, 2);
    lcd->backlight();
    return true;
}

String padTo16(const String& text) {
    String clean = text;
    if (clean.length() > 16) {
        clean = clean.substring(0, 16);
    }
    while (clean.length() < 16) {
        clean += ' ';
    }
    return clean;
}

void showLcdLines(const String& line1, const String& line2) {
    if (!ensureLcdInitialized()) {
        return;
    }
    lcd->backlight();
    lcd->setCursor(0, 0);
    lcd->print(padTo16(line1));
    lcd->setCursor(0, 1);
    lcd->print(padTo16(line2));
}

void showStandbyScreen() {
    showLcdLines("COLLEGE REMINDER", "READY - STANDBY");
}

void startBuzzerSequence(unsigned long durationMs, int repeatCount) {
    if (durationMs < 200) {
        durationMs = 200;
    }
    if (durationMs > 15000) {
        durationMs = 15000;
    }
    if (repeatCount < 1) {
        repeatCount = 1;
    }
    if (repeatCount > 10) {
        repeatCount = 10;
    }

    buzzerOnDurationMs = durationMs;
    buzzerRemainingRepeats = repeatCount;
    buzzerSequenceActive = true;
    buzzerPhaseStartMs = millis();
    setBuzzerOutput(true);
}

void stopBuzzerSequence() {
    buzzerSequenceActive = false;
    buzzerRemainingRepeats = 0;
    setBuzzerOutput(false);
}

void updateBuzzerStateMachine() {
    if (!buzzerSequenceActive) {
        return;
    }
    unsigned long now = millis();
    unsigned long elapsed = now - buzzerPhaseStartMs;

    if (buzzerPinOn) {
        if (elapsed >= buzzerOnDurationMs) {
            setBuzzerOutput(false);
            buzzerRemainingRepeats--;
            if (buzzerRemainingRepeats <= 0) {
                buzzerSequenceActive = false;
            } else {
                buzzerPhaseStartMs = now;
            }
        }
    } else {
        if (elapsed >= BUZZ_GAP_MS) {
            buzzerPhaseStartMs = now;
            setBuzzerOutput(true);
        }
    }
}

int splitFields(const String& line, String* outFields, int maxFields) {
    int count = 0;
    int start = 0;
    while (count < maxFields - 1) {
        int sep = line.indexOf('|', start);
        if (sep < 0) {
            break;
        }
        outFields[count++] = line.substring(start, sep);
        start = sep + 1;
    }
    outFields[count++] = line.substring(start);
    return count;
}

void handleSerialCommand(const String& rawLine) {
    String line = rawLine;
    line.trim();
    if (line.length() == 0) {
        return;
    }

    String fields[8];
    int fieldCount = splitFields(line, fields, 8);
    String cmd = fields[0];
    cmd.toUpperCase();

    if (cmd == "PING") {
        Serial.println("ACK|PING|READY");
        return;
    }

    if (cmd == "STATUS") {
        ensureLcdInitialized();
        Serial.print("STATUS|UPTIME=");
        Serial.print(millis());
        Serial.print(",LCD=0x");
        Serial.print(detectedLcdAddress, HEX);
        Serial.print(",LCD_OK=");
        Serial.print(lcdAvailable ? 1 : 0);
        Serial.print(",BUZZER=");
        Serial.println(buzzerSequenceActive ? 1 : 0);
        return;
    }

    if (cmd == "CLEAR") {
        stopBuzzerSequence();
        showStandbyScreen();
        Serial.println("ACK|CLEAR|OK");
        return;
    }

    if (cmd == "BUZZMODE") {
        if (fieldCount < 2) {
            Serial.println("ERR|BUZZMODE|INVALID_ARGS");
            return;
        }
        stopBuzzerSequence();
        String m = fields[1];
        m.toUpperCase();
        if (m == "ACTIVE_HIGH") {
            buzzerMode = MODE_ACTIVE_HIGH;
        } else if (m == "ACTIVE_LOW") {
            buzzerMode = MODE_ACTIVE_LOW;
        } else if (m == "PASSIVE") {
            buzzerMode = MODE_PASSIVE_TONE;
            if (fieldCount >= 3 && fields[2].toInt() >= 200) {
                buzzerToneFreqHz = fields[2].toInt();
            }
        } else {
            Serial.println("ERR|BUZZMODE|UNKNOWN_MODE");
            return;
        }
        Serial.print("ACK|BUZZMODE|");
        Serial.println(m);
        return;
    }

    if (cmd == "BUZZ") {
        if (fieldCount < 3) {
            Serial.println("ERR|BUZZ|INVALID_ARGS");
            return;
        }
        unsigned long dur = (unsigned long)fields[1].toInt();
        int rep = fields[2].toInt();
        startBuzzerSequence(dur, rep);
        Serial.println("ACK|BUZZ|OK");
        return;
    }

    if (cmd == "LCD") {
        if (fieldCount < 3) {
            Serial.println("ERR|LCD|INVALID_ARGS");
            return;
        }
        showLcdLines(fields[1], fields[2]);
        Serial.println("ACK|LCD|OK");
        return;
    }

    if (cmd == "REMIND") {
        if (fieldCount < 7) {
            Serial.println("ERR|REMIND|INVALID_ARGS");
            return;
        }
        String scheduleId = fields[1];
        String line1 = fields[2];
        String line2 = fields[3];
        bool buzzOn = fields[4].toInt() == 1;
        unsigned long dur = (unsigned long)fields[5].toInt();
        int rep = fields[6].toInt();

        showLcdLines(line1, line2);
        if (buzzOn) {
            startBuzzerSequence(dur, rep);
        }
        Serial.print("ACK|REMIND|");
        Serial.println(scheduleId);
        return;
    }

    Serial.print("ERR|UNKNOWN_CMD|");
    Serial.println(cmd);
}

void setup() {
    pinMode(PIN_BUZZER, OUTPUT);
    pinMode(PIN_LED, OUTPUT);
    setBuzzerOutput(false);

    Serial.begin(SERIAL_BAUD);
    delay(250);

    Wire.begin(PIN_I2C_SDA, PIN_I2C_SCL);
    Wire.setClock(100000);
    if (ensureLcdInitialized()) {
        showStandbyScreen();
    }

    Serial.print("READY|ESP32_REMINDER|LCD=");
    if (lcdAvailable) {
        Serial.print("0x");
        Serial.println(detectedLcdAddress, HEX);
    } else {
        Serial.println("NONE");
    }
}

void loop() {
    updateBuzzerStateMachine();

    while (Serial.available() > 0) {
        char ch = (char)Serial.read();
        if (ch == '\n') {
            handleSerialCommand(rxBuffer);
            rxBuffer = "";
        } else if (ch != '\r') {
            if (rxBuffer.length() < RX_BUFFER_MAX) {
                rxBuffer += ch;
            } else {
                rxBuffer = "";
                Serial.println("ERR|RX|FRAME_TOO_LONG");
            }
        }
    }
}

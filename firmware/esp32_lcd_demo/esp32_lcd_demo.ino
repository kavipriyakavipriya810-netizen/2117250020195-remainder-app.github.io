/*
 * Smart College Reminder System - Easy-to-Edit 16x2 I2C LCD Demo & I2C Scanner
 *
 * Edit the constants below anytime to change pins, I2C address, or default text.
 */

#include <Wire.h>
#include <LiquidCrystal_I2C.h>

// ============================================================================
// EASY-TO-EDIT CONFIGURATION (Change any values here!)
// ============================================================================
static const int     I2C_SDA_PIN        = 21;        // ESP32 SDA pin (GPIO 21)
static const int     I2C_SCL_PIN        = 22;        // ESP32 SCL pin (GPIO 22)
static const uint8_t LCD_I2C_ADDRESS    = 0x27;      // Common addresses: 0x27 or 0x3F
static const bool    AUTO_SCAN_I2C      = true;      // true = auto-find 0x27/0x3F if configured address misses
static const int     LCD_COLS           = 16;
static const int     LCD_ROWS           = 2;
static const unsigned long SERIAL_BAUD  = 115200;

// Default reminder text shown on startup & contrast adjustment helper
static const char*   DEFAULT_LINE_1     = "JAVA ASSIGNMENT";
static const char*   DEFAULT_LINE_2     = "DUE: 10:00 AM";
// ============================================================================

LiquidCrystal_I2C* lcd = nullptr;
uint8_t activeLcdAddress = LCD_I2C_ADDRESS;
bool lcdFound = false;
String rxBuffer = "";

String padTo16(const String& text) {
    String clean = text;
    if (clean.length() > LCD_COLS) {
        clean = clean.substring(0, LCD_COLS);
    }
    while (clean.length() < LCD_COLS) {
        clean += ' ';
    }
    return clean;
}

void scanI2cBus(bool verboseSerial) {
    if (verboseSerial) {
        Serial.println("I2C_SCAN|START|SDA=21,SCL=22");
    }
    int foundCount = 0;
    uint8_t firstDetected = 0;

    for (uint8_t addr = 1; addr < 127; addr++) {
        Wire.beginTransmission(addr);
        uint8_t err = Wire.endTransmission();
        if (err == 0) {
            foundCount++;
            if (firstDetected == 0) {
                firstDetected = addr;
            }
            if (verboseSerial) {
                Serial.print("I2C_SCAN|FOUND|0x");
                if (addr < 16) Serial.print("0");
                Serial.println(addr, HEX);
            }
        }
    }

    // Prefer configured LCD_I2C_ADDRESS if it responds
    Wire.beginTransmission(LCD_I2C_ADDRESS);
    if (Wire.endTransmission() == 0) {
        activeLcdAddress = LCD_I2C_ADDRESS;
        lcdFound = true;
    } else if (AUTO_SCAN_I2C && firstDetected != 0) {
        activeLcdAddress = firstDetected;
        lcdFound = true;
    } else {
        lcdFound = false;
    }

    if (verboseSerial) {
        Serial.print("I2C_SCAN|DONE|COUNT=");
        Serial.print(foundCount);
        Serial.print(",ACTIVE=0x");
        Serial.print(activeLcdAddress, HEX);
        Serial.print(",LCD_OK=");
        Serial.println(lcdFound ? 1 : 0);
    }
}

bool initLcd(bool verboseSerial) {
    scanI2cBus(verboseSerial);
    if (!lcdFound) {
        return false;
    }
    if (lcd != nullptr) {
        delete lcd;
        lcd = nullptr;
    }
    Wire.begin(I2C_SDA_PIN, I2C_SCL_PIN);
    Wire.setClock(50000); // 50 kHz for clean edges over jumper wires
    lcd = new LiquidCrystal_I2C(activeLcdAddress, LCD_COLS, LCD_ROWS);
    lcd->init();
    Wire.setClock(50000);
    lcd->backlight();
    lcd->clear();
    return true;
}

void displayTwoLines(const String& line1, const String& line2) {
    if (!lcdFound && !initLcd(false)) {
        Serial.println("LCD_DATA|ADDR=NONE,TX_ACK=ERR_NOT_FOUND");
        return;
    }
    String l1 = padTo16(line1);
    String l2 = padTo16(line2);
    lcd->backlight();
    lcd->setCursor(0, 0);
    lcd->print(l1);
    lcd->setCursor(0, 1);
    lcd->print(l2);

    Wire.beginTransmission(activeLcdAddress);
    uint8_t txErr = Wire.endTransmission();

    Serial.print("LCD_DATA|ADDR=0x");
    Serial.print(activeLcdAddress, HEX);
    Serial.print(",SDA=");
    Serial.print(I2C_SDA_PIN);
    Serial.print(",SCL=");
    Serial.print(I2C_SCL_PIN);
    Serial.print(",TX_ACK=");
    Serial.print(txErr == 0 ? "OK" : String("ERR_" + String(txErr)));
    Serial.print(",L1=");
    Serial.print(l1);
    Serial.print(",L2=");
    Serial.println(l2);
}

void runContrastTestPattern() {
    if (!initLcd(true)) {
        Serial.println("ERR|TEST|NO_I2C_LCD_FOUND");
        return;
    }
    // Flash backlight once to confirm I2C PCF8574 control is working, then show clear Line 1 + Line 2 text
    lcd->noBacklight();
    delay(200);
    lcd->backlight();
    String addrHex = String(activeLcdAddress, HEX);
    addrHex.toUpperCase();
    displayTwoLines("LCD LINE 1 TEST", "ADDR 0x" + addrHex + " LINE2");
    Serial.print("ACK|TEST|LCD=0x");
    Serial.println(addrHex);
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

void handleCommand(const String& rawLine) {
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
    } else if (cmd == "SCAN") {
        initLcd(true);
        Serial.println("ACK|SCAN|OK");
    } else if (cmd == "TEST") {
        runContrastTestPattern();
    } else if (cmd == "STATUS") {
        if (!lcdFound) initLcd(false);
        Serial.print("STATUS|UPTIME=");
        Serial.print(millis());
        Serial.print(",LCD=0x");
        Serial.print(activeLcdAddress, HEX);
        Serial.print(",LCD_OK=");
        Serial.println(lcdFound ? 1 : 0);
    } else if (cmd == "CLEAR") {
        displayTwoLines("COLLEGE REMINDER", "READY - STANDBY");
        Serial.println("ACK|CLEAR|OK");
    } else if (cmd == "LCD" && fieldCount >= 3) {
        displayTwoLines(fields[1], fields[2]);
        Serial.println("ACK|LCD|OK");
    } else if (cmd == "REMIND" && fieldCount >= 4) {
        displayTwoLines(fields[2], fields[3]);
        Serial.print("ACK|REMIND|");
        Serial.println(fields[1]);
    } else {
        Serial.print("ERR|UNKNOWN_CMD|");
        Serial.println(cmd);
    }
}

void setup() {
    Serial.begin(SERIAL_BAUD);
    delay(300);

    Wire.begin(I2C_SDA_PIN, I2C_SCL_PIN);
    Wire.setClock(100000);

    if (initLcd(true)) {
        displayTwoLines(DEFAULT_LINE_1, DEFAULT_LINE_2);
        Serial.print("READY|ESP32_LCD_DEMO|LCD=0x");
        Serial.println(activeLcdAddress, HEX);
    } else {
        Serial.println("READY|ESP32_LCD_DEMO|LCD=NONE");
    }
}

void loop() {
    while (Serial.available() > 0) {
        char ch = (char)Serial.read();
        if (ch == '\n') {
            handleCommand(rxBuffer);
            rxBuffer = "";
        } else if (ch != '\r') {
            if (rxBuffer.length() < 256) {
                rxBuffer += ch;
            } else {
                rxBuffer = "";
            }
        }
    }
}

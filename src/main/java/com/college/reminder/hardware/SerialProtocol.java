package com.college.reminder.hardware;

import com.college.reminder.model.ReminderTask;
import com.college.reminder.util.DateTimeUtil;

/**
 * Defines and validates the line-based ASCII serial communication protocol
 * between the Java Swing desktop application and the ESP32 controller.
 */
public final class SerialProtocol {

    public static final int LCD_COLUMNS = 16;
    public static final String DELIMITER = "|";

    private SerialProtocol() {
    }

    public static String buildPingCommand() {
        return "PING";
    }

    public static String buildStatusCommand() {
        return "STATUS";
    }

    public static String buildClearCommand() {
        return "CLEAR";
    }

    public static String buildScanCommand() {
        return "SCAN";
    }

    public static String buildTestCommand() {
        return "TEST";
    }

    public static String buildBuzzCommand(int durationMs, int repeatCount) {
        int safeDuration = Math.max(200, Math.min(15000, durationMs));
        int safeRepeat = Math.max(1, Math.min(10, repeatCount));
        return "BUZZ" + DELIMITER + safeDuration + DELIMITER + safeRepeat;
    }

    public static String buildBuzzModeCommand(String mode, int freqHz) {
        String safeMode = sanitizeField(mode).toUpperCase();
        if ("PASSIVE".equals(safeMode)) {
            int safeFreq = Math.max(200, Math.min(10000, freqHz));
            return "BUZZMODE" + DELIMITER + safeMode + DELIMITER + safeFreq;
        }
        return "BUZZMODE" + DELIMITER + safeMode;
    }

    public static String buildLcdCommand(String line1, String line2) {
        return "LCD" + DELIMITER + formatLcdLine(line1) + DELIMITER + formatLcdLine(line2);
    }

    /**
     * Formats an LCD command for an active upcoming reminder in the PriorityQueue.
     */
    public static String buildActiveReminderLcdCommand(ReminderTask nextTask) {
        String line1 = formatLcdLine(nextTask.getTaskName().toUpperCase());
        String line2 = formatLcdLine("NEXT: " + DateTimeUtil.formatDueTime12h(nextTask.getDueDateTime()));
        return buildLcdCommand(line1, line2);
    }

    /**
     * Formats REMIND frame:
     * REMIND|<scheduleId>|<line1>|<line2>|<buzzerOn>|<durationMs>|<repeatCount>
     */
    public static String buildRemindCommand(
            ReminderTask task,
            boolean buzzerEnabled,
            int buzzerDurationMs,
            int buzzerRepeatCount
    ) {
        String line1 = formatLcdLine(task.getTaskName().toUpperCase());
        String line2 = formatLcdLine("DUE: " + DateTimeUtil.formatDueTime12h(task.getDueDateTime()));
        int buzzFlag = buzzerEnabled ? 1 : 0;
        int safeDuration = Math.max(200, Math.min(15000, buzzerDurationMs));
        int safeRepeat = Math.max(1, Math.min(10, buzzerRepeatCount));

        return "REMIND" + DELIMITER
                + task.getScheduleId() + DELIMITER
                + line1 + DELIMITER
                + line2 + DELIMITER
                + buzzFlag + DELIMITER
                + safeDuration + DELIMITER
                + safeRepeat;
    }

    public static String formatLcdLine(String text) {
        String sanitized = sanitizeField(text);
        if (sanitized.length() > LCD_COLUMNS) {
            return sanitized.substring(0, LCD_COLUMNS).trim();
        }
        return sanitized;
    }

    public static String sanitizeField(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '|' || c == '\r' || c == '\n') {
                sb.append(' ');
            } else if (c >= 32 && c <= 126) {
                sb.append(c);
            }
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    public static boolean isValidIncomingFrame(String line) {
        if (line == null || line.isBlank()) {
            return false;
        }
        String trimmed = line.trim();
        return trimmed.startsWith("READY|")
                || trimmed.startsWith("ACK|")
                || trimmed.startsWith("STATUS|")
                || trimmed.startsWith("I2C_SCAN|")
                || trimmed.startsWith("LCD_DATA|")
                || trimmed.startsWith("ERR|");
    }

    public static ParsedResponse parseResponse(String line) {
        if (!isValidIncomingFrame(line)) {
            return null;
        }
        String[] parts = line.trim().split("\\|", 3);
        String type = parts[0];
        String code = parts.length > 1 ? parts[1] : "";
        String detail = parts.length > 2 ? parts[2] : "";
        return new ParsedResponse(type, code, detail, line.trim());
    }

    public record ParsedResponse(String type, String code, String detail, String rawLine) {
        public boolean isAckFor(String command) {
            return "ACK".equals(type) && command.equalsIgnoreCase(code);
        }

        public boolean isError() {
            return "ERR".equals(type);
        }
    }
}

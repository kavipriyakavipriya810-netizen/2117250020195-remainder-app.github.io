package com.college.reminder.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-user application, notification, and ESP32 hardware settings.
 */
public class ApplicationSettings {

    private long id;
    private long userId;
    private boolean buzzerEnabled = true;
    private boolean desktopNotificationsEnabled = true;
    private String defaultIntervals = "60,30,15";
    private String serialPort = "";
    private int baudRate = 115200;
    private int buzzerDurationMs = 2000;
    private int buzzerRepeatCount = 2;
    private boolean autoConnectHardware = true;

    public ApplicationSettings() {
    }

    public ApplicationSettings(long userId) {
        this.userId = userId;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public boolean isBuzzerEnabled() {
        return buzzerEnabled;
    }

    public void setBuzzerEnabled(boolean buzzerEnabled) {
        this.buzzerEnabled = buzzerEnabled;
    }

    public boolean isDesktopNotificationsEnabled() {
        return desktopNotificationsEnabled;
    }

    public void setDesktopNotificationsEnabled(boolean desktopNotificationsEnabled) {
        this.desktopNotificationsEnabled = desktopNotificationsEnabled;
    }

    public String getDefaultIntervals() {
        return defaultIntervals;
    }

    public void setDefaultIntervals(String defaultIntervals) {
        this.defaultIntervals = defaultIntervals != null ? defaultIntervals : "60,30,15";
    }

    public List<Integer> getDefaultIntervalMinutesList() {
        List<Integer> list = new ArrayList<>();
        if (defaultIntervals == null || defaultIntervals.isBlank()) {
            return list;
        }
        for (String token : defaultIntervals.split(",")) {
            try {
                int mins = Integer.parseInt(token.trim());
                if (mins > 0 && !list.contains(mins)) {
                    list.add(mins);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return list;
    }

    public String getSerialPort() {
        return serialPort;
    }

    public void setSerialPort(String serialPort) {
        this.serialPort = serialPort != null ? serialPort.trim() : "";
    }

    public int getBaudRate() {
        return baudRate;
    }

    public void setBaudRate(int baudRate) {
        this.baudRate = baudRate > 0 ? baudRate : 115200;
    }

    public int getBuzzerDurationMs() {
        return buzzerDurationMs;
    }

    public void setBuzzerDurationMs(int buzzerDurationMs) {
        this.buzzerDurationMs = Math.max(200, Math.min(15000, buzzerDurationMs));
    }

    public int getBuzzerRepeatCount() {
        return buzzerRepeatCount;
    }

    public void setBuzzerRepeatCount(int buzzerRepeatCount) {
        this.buzzerRepeatCount = Math.max(1, Math.min(10, buzzerRepeatCount));
    }

    public boolean isAutoConnectHardware() {
        return autoConnectHardware;
    }

    public void setAutoConnectHardware(boolean autoConnectHardware) {
        this.autoConnectHardware = autoConnectHardware;
    }
}

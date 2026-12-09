package com.college.reminder.hardware;

/**
 * Callback interface for ESP32 serial connection state and message events.
 */
public interface HardwareStatusListener {

    void onConnectionChanged(boolean connected, String portName, String statusMessage);

    void onMessageReceived(SerialProtocol.ParsedResponse response);

    void onHardwareError(String errorMessage);
}

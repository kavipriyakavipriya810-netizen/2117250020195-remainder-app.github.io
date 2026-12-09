package com.college.reminder;

import com.college.reminder.hardware.Esp32SerialManager;
import com.college.reminder.hardware.HardwareStatusListener;
import com.college.reminder.hardware.SerialProtocol;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.TaskCategory;

import java.time.LocalDateTime;

/**
 * Interactive CLI hardware verification runner using the real Esp32SerialManager (jSerialComm).
 */
public class HardwareVerificationCli {

    public static void main(String[] args) throws Exception {
        String portName = args.length > 0 ? args[0] : "COM4";

        Esp32SerialManager manager = new Esp32SerialManager();
        manager.setReconnectEnabled(false);

        System.out.println("Detected serial ports: " + manager.listAvailablePorts());
        manager.addListener(new HardwareStatusListener() {
            @Override
            public void onConnectionChanged(boolean connected, String port, String statusMessage) {
                System.out.println("[CONN] connected=" + connected + " port=" + port + " msg=" + statusMessage);
            }

            @Override
            public void onMessageReceived(SerialProtocol.ParsedResponse response) {
                System.out.println("[RX] " + response.rawLine());
            }

            @Override
            public void onHardwareError(String errorMessage) {
                System.err.println("[ERR] " + errorMessage);
            }
        });

        boolean connected = manager.connect(portName, 115200);
        if (!connected) {
            System.err.println("Failed to connect to " + portName);
            System.exit(1);
        }

        // Wait briefly for ESP32 boot/READY message after serial open
        Thread.sleep(1500);
        manager.requestStatus();
        Thread.sleep(400);

        System.out.println("Sending BUZZ test (PASSIVE PWM 2500 Hz, 2 x 600ms)...");
        boolean buzzAck = manager.sendBuzzTest(600, 2);
        System.out.println("BUZZ ACK = " + buzzAck);
        Thread.sleep(2000);

        ReminderTask sampleTask = new ReminderTask(
                99L,
                1L,
                1L,
                "Java Assignment",
                "Hardware Reminder Alert Test",
                TaskCategory.ASSIGNMENT,
                "CS301",
                LocalDateTime.of(2026, 12, 15, 10, 0),
                LocalDateTime.now(),
                PriorityLevel.HIGH,
                "Hardware Test",
                false
        );

        System.out.println("Sending REMIND alert (JAVA ASSIGNMENT / DUE: 10:00 AM, 1 x 900ms)...");
        boolean remindAck = manager.sendReminderAlert(sampleTask, true, 900, 1);
        System.out.println("REMIND ACK = " + remindAck);
        Thread.sleep(1400);

        boolean clearAck = manager.clearDisplayAndBuzzer();
        System.out.println("CLEAR ACK = " + clearAck);

        manager.disconnect();

        if (!buzzAck || !remindAck || !clearAck) {
            System.exit(2);
        }
        System.out.println("HARDWARE REMINDER & BUZZER VERIFICATION PASSED!");
    }
}

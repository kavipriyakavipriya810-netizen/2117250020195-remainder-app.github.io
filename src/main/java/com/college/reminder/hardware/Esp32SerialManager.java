package com.college.reminder.hardware;

import com.college.reminder.model.ReminderTask;
import com.fazecast.jSerialComm.SerialPort;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Manages USB serial communication with the ESP32 reminder controller using jSerialComm.
 * Supports COM port detection, connection management, frame validation, ACK verification,
 * and automatic reconnection when disconnected unexpectedly.
 */
public class Esp32SerialManager {

    public static final int DEFAULT_BAUD_RATE = 115200;

    private final List<HardwareStatusListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicBoolean manualDisconnect = new AtomicBoolean(false);
    private final AtomicBoolean reconnectEnabled = new AtomicBoolean(true);

    private volatile SerialPort activePort;
    private volatile String configuredPortName = "";
    private volatile int configuredBaudRate = DEFAULT_BAUD_RATE;
    private volatile Thread readerThread;
    private volatile ScheduledExecutorService reconnectExecutor;

    private final AtomicReference<PendingAck> pendingAck = new AtomicReference<>();

    private static final class PendingAck {
        final String expectedCommand;
        final CountDownLatch latch = new CountDownLatch(1);
        volatile SerialProtocol.ParsedResponse response;

        PendingAck(String expectedCommand) {
            this.expectedCommand = expectedCommand;
        }
    }

    public record PortInfo(String systemPortName, String descriptiveName) {
        @Override
        public String toString() {
            if (descriptiveName == null || descriptiveName.isBlank()) {
                return systemPortName;
            }
            return systemPortName + " - " + descriptiveName;
        }
    }

    public void addListener(HardwareStatusListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(HardwareStatusListener listener) {
        listeners.remove(listener);
    }

    public List<PortInfo> listAvailablePorts() {
        SerialPort[] ports = SerialPort.getCommPorts();
        List<PortInfo> result = new ArrayList<>();
        for (SerialPort port : ports) {
            result.add(new PortInfo(port.getSystemPortName(), port.getDescriptivePortName()));
        }
        return result;
    }

    public boolean isConnected() {
        return connected.get() && activePort != null && activePort.isOpen();
    }

    public String getConnectedPortName() {
        return isConnected() ? activePort.getSystemPortName() : "";
    }

    public void setReconnectEnabled(boolean enabled) {
        this.reconnectEnabled.set(enabled);
    }

    public synchronized boolean connect(String portName, int baudRate) {
        if (portName == null || portName.isBlank()) {
            notifyError("No COM port selected for ESP32.");
            return false;
        }

        disconnectInternal(false);
        manualDisconnect.set(false);
        this.configuredPortName = portName.trim();
        this.configuredBaudRate = baudRate > 0 ? baudRate : DEFAULT_BAUD_RATE;

        SerialPort port;
        try {
            port = SerialPort.getCommPort(this.configuredPortName);
        } catch (Exception ex) {
            notifyError("Invalid COM port '" + this.configuredPortName + "': " + ex.getMessage());
            return false;
        }

        port.setBaudRate(this.configuredBaudRate);
        port.setNumDataBits(8);
        port.setNumStopBits(SerialPort.ONE_STOP_BIT);
        port.setParity(SerialPort.NO_PARITY);
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 1000, 1000);

        if (!port.openPort()) {
            notifyError("Failed to open COM port " + this.configuredPortName
                    + ". Ensure ESP32 is connected and not in use by Arduino Serial Monitor.");
            startReconnectMonitorIfNeeded();
            return false;
        }

        this.activePort = port;
        this.connected.set(true);
        startReaderThread(port);
        notifyConnectionChanged(true, this.configuredPortName, "Connected to " + this.configuredPortName);

        // ESP32 resets briefly when serial opens; verify responsiveness asynchronously/with short wait
        if (!sendAndAwaitAck(SerialProtocol.buildPingCommand(), "PING", 2500)) {
            // Try once more after ESP32 boot delay
            sendAndAwaitAck(SerialProtocol.buildPingCommand(), "PING", 2000);
        }
        return true;
    }

    public synchronized void disconnect() {
        manualDisconnect.set(true);
        stopReconnectMonitor();
        disconnectInternal(true);
    }

    private synchronized void disconnectInternal(boolean notify) {
        connected.set(false);
        Thread reader = this.readerThread;
        this.readerThread = null;
        if (reader != null) {
            reader.interrupt();
        }
        SerialPort port = this.activePort;
        this.activePort = null;
        if (port != null && port.isOpen()) {
            try {
                port.closePort();
            } catch (Exception ignored) {
            }
        }
        if (notify) {
            notifyConnectionChanged(false, "", "Disconnected");
        }
    }

    public boolean sendReminderAlert(
            ReminderTask task,
            boolean buzzerEnabled,
            int buzzerDurationMs,
            int buzzerRepeatCount
    ) {
        if (!isConnected()) {
            return false;
        }
        String frame = SerialProtocol.buildRemindCommand(task, buzzerEnabled, buzzerDurationMs, buzzerRepeatCount);
        return sendAndAwaitAck(frame, "REMIND", 2500);
    }

    public boolean sendBuzzTest(int durationMs, int repeatCount) {
        if (!isConnected()) {
            notifyError("ESP32 is not connected.");
            return false;
        }
        return sendAndAwaitAck(SerialProtocol.buildBuzzCommand(durationMs, repeatCount), "BUZZ", 2500);
    }

    public boolean setBuzzerMode(String mode, int freqHz) {
        if (!isConnected()) {
            notifyError("ESP32 is not connected.");
            return false;
        }
        return sendAndAwaitAck(SerialProtocol.buildBuzzModeCommand(mode, freqHz), "BUZZMODE", 2500);
    }

    public boolean sendLcdTest(String line1, String line2) {
        if (!isConnected()) {
            notifyError("ESP32 is not connected.");
            return false;
        }
        return sendAndAwaitAck(SerialProtocol.buildLcdCommand(line1, line2), "LCD", 2500);
    }

    /**
     * Displays an active upcoming reminder on the 16x2 I2C LCD without triggering the buzzer.
     */
    public boolean displayActiveReminder(ReminderTask nextTask) {
        if (!isConnected() || nextTask == null) {
            return false;
        }
        return sendAndAwaitAck(SerialProtocol.buildActiveReminderLcdCommand(nextTask), "LCD", 2500);
    }

    public boolean clearDisplayAndBuzzer() {
        if (!isConnected()) {
            return false;
        }
        return sendAndAwaitAck(SerialProtocol.buildClearCommand(), "CLEAR", 2000);
    }

    public boolean requestStatus() {
        if (!isConnected()) {
            return false;
        }
        return sendRawLine(SerialProtocol.buildStatusCommand());
    }

    public boolean scanI2cBus() {
        if (!isConnected()) {
            return false;
        }
        return sendAndAwaitAck(SerialProtocol.buildScanCommand(), "SCAN", 2500);
    }

    public boolean runLcdContrastTest() {
        if (!isConnected()) {
            return false;
        }
        return sendAndAwaitAck(SerialProtocol.buildTestCommand(), "TEST", 2500);
    }

    private boolean sendAndAwaitAck(String frame, String expectedCommand, long timeoutMs) {
        PendingAck waiter = new PendingAck(expectedCommand);
        pendingAck.set(waiter);
        try {
            if (!sendRawLine(frame)) {
                return false;
            }
            boolean signaled = waiter.latch.await(timeoutMs, TimeUnit.MILLISECONDS);
            return signaled && waiter.response != null && waiter.response.isAckFor(expectedCommand);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            pendingAck.compareAndSet(waiter, null);
        }
    }

    private synchronized boolean sendRawLine(String frame) {
        SerialPort port = this.activePort;
        if (port == null || !port.isOpen()) {
            handleUnexpectedDisconnect("ESP32 serial port is closed.");
            return false;
        }
        try {
            OutputStream out = port.getOutputStream();
            byte[] bytes = (frame + "\n").getBytes(StandardCharsets.UTF_8);
            out.write(bytes);
            out.flush();
            return true;
        } catch (IOException ex) {
            handleUnexpectedDisconnect("Serial write failed: " + ex.getMessage());
            return false;
        }
    }

    private void startReaderThread(SerialPort port) {
        Thread t = new Thread(() -> {
            ByteArrayOutputStream lineBuffer = new ByteArrayOutputStream(128);
            byte[] chunk = new byte[256];
            try {
                while (connected.get() && !Thread.currentThread().isInterrupted() && port.isOpen()) {
                    int available = port.bytesAvailable();
                    if (available < 0) {
                        handleUnexpectedDisconnect("ESP32 disconnected from " + port.getSystemPortName());
                        break;
                    }
                    if (available == 0) {
                        try {
                            Thread.sleep(15);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                        continue;
                    }
                    int toRead = Math.min(available, chunk.length);
                    int bytesRead = port.readBytes(chunk, toRead);
                    if (bytesRead <= 0) {
                        continue;
                    }
                    for (int i = 0; i < bytesRead; i++) {
                        byte b = chunk[i];
                        if (b == '\n') {
                            String line = lineBuffer.toString(StandardCharsets.UTF_8).trim();
                            lineBuffer.reset();
                            processIncomingLine(line);
                        } else if (b != '\r') {
                            if (lineBuffer.size() < 512) {
                                lineBuffer.write(b);
                            } else {
                                lineBuffer.reset();
                            }
                        }
                    }
                }
            } catch (Exception ex) {
                if (connected.get() && !manualDisconnect.get()) {
                    handleUnexpectedDisconnect("Serial connection lost: " + ex.getMessage());
                }
            }
        }, "esp32-serial-reader");
        t.setDaemon(true);
        this.readerThread = t;
        t.start();
    }

    private void processIncomingLine(String line) {
        SerialProtocol.ParsedResponse parsed = SerialProtocol.parseResponse(line);
        if (parsed == null) {
            return;
        }
        PendingAck waiter = pendingAck.get();
        if (waiter != null && parsed.isAckFor(waiter.expectedCommand)) {
            waiter.response = parsed;
            waiter.latch.countDown();
        }
        for (HardwareStatusListener listener : listeners) {
            listener.onMessageReceived(parsed);
        }
        if (parsed.isError()) {
            notifyError("ESP32 reported error: " + parsed.code() + " " + parsed.detail());
        }
    }

    private void handleUnexpectedDisconnect(String reason) {
        if (!connected.get()) {
            return;
        }
        disconnectInternal(false);
        notifyConnectionChanged(false, "", reason);
        notifyError(reason);
        startReconnectMonitorIfNeeded();
    }

    private synchronized void startReconnectMonitorIfNeeded() {
        if (!reconnectEnabled.get() || manualDisconnect.get() || configuredPortName.isBlank()) {
            return;
        }
        if (reconnectExecutor != null && !reconnectExecutor.isShutdown()) {
            return;
        }
        reconnectExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "esp32-reconnect");
            t.setDaemon(true);
            return t;
        });
        reconnectExecutor.scheduleWithFixedDelay(() -> {
            if (manualDisconnect.get() || !reconnectEnabled.get()) {
                stopReconnectMonitor();
                return;
            }
            if (isConnected()) {
                stopReconnectMonitor();
                return;
            }
            for (PortInfo info : listAvailablePorts()) {
                if (info.systemPortName().equalsIgnoreCase(configuredPortName)) {
                    if (connect(configuredPortName, configuredBaudRate)) {
                        stopReconnectMonitor();
                    }
                    break;
                }
            }
        }, 5, 5, TimeUnit.SECONDS);
    }

    private synchronized void stopReconnectMonitor() {
        if (reconnectExecutor != null) {
            reconnectExecutor.shutdownNow();
            reconnectExecutor = null;
        }
    }

    private void notifyConnectionChanged(boolean isConn, String port, String message) {
        for (HardwareStatusListener listener : listeners) {
            listener.onConnectionChanged(isConn, port, message);
        }
    }

    private void notifyError(String message) {
        for (HardwareStatusListener listener : listeners) {
            listener.onHardwareError(message);
        }
    }
}

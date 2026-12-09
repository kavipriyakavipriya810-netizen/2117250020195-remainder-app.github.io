package com.college.reminder;

import com.college.reminder.hardware.SerialProtocol;
import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.TaskCategory;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SerialProtocolTest {

    @Test
    void buildsValidRemindCommandWith16CharLcdFormatting() {
        ReminderTask task = new ReminderTask(
                42L,
                10L,
                1L,
                "Java|Assignment\nVery Long Name",
                "Submit on portal",
                TaskCategory.ASSIGNMENT,
                "CS201",
                LocalDateTime.of(2026, 12, 15, 10, 0),
                LocalDateTime.of(2026, 12, 15, 9, 30),
                PriorityLevel.HIGH,
                "30 min before",
                false
        );

        String cmd = SerialProtocol.buildRemindCommand(task, true, 2000, 2);
        String[] parts = cmd.split("\\|");
        assertEquals(7, parts.length);
        assertEquals("REMIND", parts[0]);
        assertEquals("42", parts[1]);
        assertTrue(parts[2].length() <= 16);
        assertFalse(parts[2].contains("\n"));
        assertEquals("DUE: 10:00 AM", parts[3]);
        assertEquals("1", parts[4]);
        assertEquals("2000", parts[5]);
        assertEquals("2", parts[6]);

        String activeLcd = SerialProtocol.buildActiveReminderLcdCommand(task);
        String[] lcdParts = activeLcd.split("\\|");
        assertEquals(3, lcdParts.length);
        assertEquals("LCD", lcdParts[0]);
        assertTrue(lcdParts[1].length() <= 16);
        assertEquals("NEXT: 10:00 AM", lcdParts[2]);
    }

    @Test
    void parsesEsp32ResponsesCorrectly() {
        SerialProtocol.ParsedResponse ack = SerialProtocol.parseResponse("ACK|REMIND|42");
        assertNotNull(ack);
        assertTrue(ack.isAckFor("REMIND"));
        assertEquals("42", ack.detail());

        SerialProtocol.ParsedResponse err = SerialProtocol.parseResponse("ERR|BUZZ|INVALID_ARGS");
        assertNotNull(err);
        assertTrue(err.isError());
    }
}

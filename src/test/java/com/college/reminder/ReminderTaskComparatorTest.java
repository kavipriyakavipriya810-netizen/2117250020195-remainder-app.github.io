package com.college.reminder;

import com.college.reminder.model.PriorityLevel;
import com.college.reminder.model.ReminderTask;
import com.college.reminder.model.ReminderTaskComparator;
import com.college.reminder.model.TaskCategory;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.PriorityQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReminderTaskComparatorTest {

    @Test
    void ordersEarliestTriggerFirstThenByPriorityLevel() {
        PriorityQueue<ReminderTask> pq = new PriorityQueue<>(ReminderTaskComparator.INSTANCE);
        LocalDateTime due = LocalDateTime.of(2026, 12, 15, 10, 0);

        ReminderTask t3 = new ReminderTask(3L, 1L, 1L, "Java Assignment", "", TaskCategory.ASSIGNMENT,
                "CS101", due, LocalDateTime.of(2026, 12, 15, 9, 45), PriorityLevel.HIGH, "15 min before", false);
        ReminderTask t1 = new ReminderTask(1L, 1L, 1L, "Java Assignment", "", TaskCategory.ASSIGNMENT,
                "CS101", due, LocalDateTime.of(2026, 12, 15, 9, 0), PriorityLevel.HIGH, "1 hour before", false);
        ReminderTask t2Low = new ReminderTask(2L, 2L, 1L, "Seminar Prep", "", TaskCategory.SEMINAR,
                "CS202", due, LocalDateTime.of(2026, 12, 15, 9, 30), PriorityLevel.LOW, "30 min before", false);
        ReminderTask t2Crit = new ReminderTask(4L, 3L, 1L, "Exam Alert", "", TaskCategory.EXAMINATION,
                "CS301", due, LocalDateTime.of(2026, 12, 15, 9, 30), PriorityLevel.CRITICAL, "30 min before", false);

        pq.add(t3);
        pq.add(t2Low);
        pq.add(t1);
        pq.add(t2Crit);

        assertEquals(1L, pq.poll().getScheduleId());     // 9:00 AM
        assertEquals(4L, pq.poll().getScheduleId());     // 9:30 AM (CRITICAL beats LOW)
        assertEquals(2L, pq.poll().getScheduleId());     // 9:30 AM (LOW)
        assertEquals(3L, pq.poll().getScheduleId());     // 9:45 AM
    }
}

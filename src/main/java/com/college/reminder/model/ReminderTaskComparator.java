package com.college.reminder.model;

import java.util.Comparator;

/**
 * Comparator for PriorityQueue ordering:
 * 1. Earliest trigger date & time comes first.
 * 2. On identical trigger time, higher PriorityLevel (CRITICAL -> LOW) comes first.
 * 3. Earlier due date/time breaks ties.
 * 4. Schedule ID ensures deterministic total ordering.
 */
public class ReminderTaskComparator implements Comparator<ReminderTask> {

    public static final ReminderTaskComparator INSTANCE = new ReminderTaskComparator();

    @Override
    public int compare(ReminderTask a, ReminderTask b) {
        int triggerCmp = a.getTriggerDateTime().compareTo(b.getTriggerDateTime());
        if (triggerCmp != 0) {
            return triggerCmp;
        }

        int priorityCmp = Integer.compare(a.getPriorityLevel().getRank(), b.getPriorityLevel().getRank());
        if (priorityCmp != 0) {
            return priorityCmp;
        }

        int dueCmp = a.getDueDateTime().compareTo(b.getDueDateTime());
        if (dueCmp != 0) {
            return dueCmp;
        }

        return Long.compare(a.getScheduleId(), b.getScheduleId());
    }
}

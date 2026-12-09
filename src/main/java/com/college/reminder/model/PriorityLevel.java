package com.college.reminder.model;

/**
 * Task urgency levels used for visual highlighting and tie-breaking in the PriorityQueue.
 */
public enum PriorityLevel {
    LOW("Low", 4),
    MEDIUM("Medium", 3),
    HIGH("High", 2),
    CRITICAL("Critical", 1);

    private final String displayName;
    private final int rank;

    PriorityLevel(String displayName, int rank) {
        this.displayName = displayName;
        this.rank = rank;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Lower rank value means higher urgency (CRITICAL = 1, LOW = 4).
     */
    public int getRank() {
        return rank;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static PriorityLevel fromString(String value) {
        if (value == null) {
            return MEDIUM;
        }
        for (PriorityLevel level : values()) {
            if (level.name().equalsIgnoreCase(value.trim()) || level.displayName.equalsIgnoreCase(value.trim())) {
                return level;
            }
        }
        return MEDIUM;
    }
}

package com.cinema.entity;

import java.time.LocalTime;

/**
 * Ba ca làm việc chuẩn trong ngày tại rạp.
 */
public enum ShiftType {
    MORNING("Ca sáng", LocalTime.of(8, 0), LocalTime.of(13, 0)),
    AFTERNOON("Ca chiều", LocalTime.of(13, 0), LocalTime.of(18, 0)),
    EVENING("Ca tối", LocalTime.of(18, 0), LocalTime.of(23, 0));

    private final String label;
    private final LocalTime defaultStart;
    private final LocalTime defaultEnd;

    ShiftType(String label, LocalTime defaultStart, LocalTime defaultEnd) {
        this.label = label;
        this.defaultStart = defaultStart;
        this.defaultEnd = defaultEnd;
    }

    public String getLabel() {
        return label;
    }

    public LocalTime getDefaultStart() {
        return defaultStart;
    }

    public LocalTime getDefaultEnd() {
        return defaultEnd;
    }
}

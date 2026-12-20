package com.cinema.dto.admin.staff;

import com.cinema.entity.EmployeeShift;
import com.cinema.entity.ShiftType;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record EmployeeShiftResponse(
        Long id,
        Long employeeId,
        String employeeUsername,
        String employeeFullName,
        LocalDate workDate,
        ShiftType shiftType,
        String shiftLabel,
        LocalTime startTime,
        LocalTime endTime,
        long scheduledMinutes,
        Instant checkInAt,
        Instant checkOutAt,
        long workedMinutes,
        String attendanceStatus,
        String note) {

    public static EmployeeShiftResponse from(EmployeeShift shift) {
        long scheduled = Math.max(0, Duration.between(shift.getStartTime(), shift.getEndTime()).toMinutes());
        long worked = 0;
        String status = "NOT_STARTED";
        if (shift.getCheckInAt() != null && shift.getCheckOutAt() != null) {
            worked = Math.max(0, Duration.between(shift.getCheckInAt(), shift.getCheckOutAt()).toMinutes());
            status = "CHECKED_OUT";
        } else if (shift.getCheckInAt() != null) {
            status = "CHECKED_IN";
        }
        return new EmployeeShiftResponse(
                shift.getId(),
                shift.getEmployee().getId(),
                shift.getEmployee().getUsername(),
                shift.getEmployee().getFullName(),
                shift.getWorkDate(),
                shift.getShiftType(),
                shift.getShiftType().getLabel(),
                shift.getStartTime(),
                shift.getEndTime(),
                scheduled,
                shift.getCheckInAt(),
                shift.getCheckOutAt(),
                worked,
                status,
                shift.getNote());
    }
}

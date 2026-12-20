package com.cinema.dto.admin.staff;

public record EmployeeHoursSummary(
        Long employeeId,
        String employeeUsername,
        String employeeFullName,
        int totalShifts,
        long scheduledMinutes,
        long workedMinutes,
        int checkedInCount,
        int completedCount) {
}

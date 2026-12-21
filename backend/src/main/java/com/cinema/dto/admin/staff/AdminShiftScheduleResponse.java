package com.cinema.dto.admin.staff;

import java.time.LocalDate;
import java.util.List;

public record AdminShiftScheduleResponse(
        LocalDate fromDate,
        LocalDate toDate,
        List<EmployeeShiftResponse> shifts,
        List<EmployeeHoursSummary> employeeSummaries) {
}

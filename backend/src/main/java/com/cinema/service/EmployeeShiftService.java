package com.cinema.service;

import com.cinema.dto.admin.staff.AdminShiftCreateRequest;
import com.cinema.dto.admin.staff.AdminShiftScheduleResponse;
import com.cinema.dto.admin.staff.AdminShiftUpdateRequest;
import com.cinema.dto.admin.staff.EmployeeShiftResponse;
import java.time.LocalDate;

public interface EmployeeShiftService {

    AdminShiftScheduleResponse getAdminSchedule(LocalDate fromDate, LocalDate toDate);

    EmployeeShiftResponse assignShift(String adminUsername, AdminShiftCreateRequest request);

    EmployeeShiftResponse updateShift(Long shiftId, AdminShiftUpdateRequest request);

    void deleteShift(Long shiftId);

    AdminShiftScheduleResponse getMySchedule(String username, LocalDate fromDate, LocalDate toDate);

    EmployeeShiftResponse checkIn(String username, Long shiftId);

    EmployeeShiftResponse checkOut(String username, Long shiftId);
}

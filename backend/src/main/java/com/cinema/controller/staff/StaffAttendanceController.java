package com.cinema.controller.staff;

import com.cinema.common.ApiResponse;
import com.cinema.dto.admin.staff.AdminShiftScheduleResponse;
import com.cinema.dto.admin.staff.EmployeeShiftResponse;
import com.cinema.service.EmployeeShiftService;
import io.swagger.v3.oas.annotations.Operation;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/shifts")
public class StaffAttendanceController {

    private final EmployeeShiftService shiftService;

    public StaffAttendanceController(EmployeeShiftService shiftService) {
        this.shiftService = shiftService;
    }

    @GetMapping("/me")
    @Operation(summary = "Xem lịch ca làm và tổng giờ chấm công của tôi")
    public ApiResponse<AdminShiftScheduleResponse> mySchedule(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.ok(shiftService.getMySchedule(authentication.getName(), fromDate, toDate));
    }

    @PostMapping("/{shiftId}/check-in")
    @Operation(summary = "Nhân viên check-in vào ca làm")
    public ApiResponse<EmployeeShiftResponse> checkIn(
            Authentication authentication,
            @PathVariable Long shiftId) {
        return ApiResponse.ok(shiftService.checkIn(authentication.getName(), shiftId));
    }

    @PostMapping("/{shiftId}/check-out")
    @Operation(summary = "Nhân viên check-out kết thúc ca làm")
    public ApiResponse<EmployeeShiftResponse> checkOut(
            Authentication authentication,
            @PathVariable Long shiftId) {
        return ApiResponse.ok(shiftService.checkOut(authentication.getName(), shiftId));
    }
}

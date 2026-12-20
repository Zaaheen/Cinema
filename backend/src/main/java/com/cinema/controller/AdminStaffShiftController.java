package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.dto.admin.staff.AdminShiftCreateRequest;
import com.cinema.dto.admin.staff.AdminShiftScheduleResponse;
import com.cinema.dto.admin.staff.AdminShiftUpdateRequest;
import com.cinema.dto.admin.staff.EmployeeShiftResponse;
import com.cinema.service.EmployeeShiftService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/staff-shifts")
public class AdminStaffShiftController {

    private final EmployeeShiftService shiftService;

    public AdminStaffShiftController(EmployeeShiftService shiftService) {
        this.shiftService = shiftService;
    }

    @GetMapping
    @Operation(summary = "Xem lịch phân ca và tổng giờ làm nhân viên theo tuần")
    public ApiResponse<AdminShiftScheduleResponse> schedule(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.ok(shiftService.getAdminSchedule(fromDate, toDate));
    }

    @PostMapping
    @Operation(summary = "Phân ca làm việc cho nhân viên")
    public ResponseEntity<ApiResponse<EmployeeShiftResponse>> assign(
            Authentication authentication,
            @Valid @RequestBody AdminShiftCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(shiftService.assignShift(authentication.getName(), request)));
    }

    @PutMapping("/{shiftId}")
    @Operation(summary = "Cập nhật ngày, ca hoặc giờ làm của phân công")
    public ApiResponse<EmployeeShiftResponse> update(
            @PathVariable Long shiftId,
            @Valid @RequestBody AdminShiftUpdateRequest request) {
        return ApiResponse.ok(shiftService.updateShift(shiftId, request));
    }

    @DeleteMapping("/{shiftId}")
    @Operation(summary = "Xóa phân công ca làm (khi chưa chấm công)")
    public ApiResponse<Void> delete(@PathVariable Long shiftId) {
        shiftService.deleteShift(shiftId);
        return ApiResponse.ok("Đã xóa ca làm");
    }
}

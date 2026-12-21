package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.common.PageResponse;
import com.cinema.dto.admin.staff.AdminStaffCreateRequest;
import com.cinema.dto.admin.staff.AdminAccountRoleRequest;
import com.cinema.dto.admin.staff.AdminAccountRoleResponse;
import com.cinema.dto.admin.staff.AdminStaffResponse;
import com.cinema.dto.admin.staff.AdminStaffUpdateRequest;
import com.cinema.entity.UserStatus;
import com.cinema.service.AdminStaffService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/admin/staff")
public class AdminStaffController {

    private final AdminStaffService adminStaffService;

    public AdminStaffController(AdminStaffService adminStaffService) {
        this.adminStaffService = adminStaffService;
    }

    @GetMapping("/accounts/{userId}/role")
    @Operation(summary = "Tra cứu tài khoản và vai trò theo ID người dùng")
    public ApiResponse<AdminAccountRoleResponse> accountRole(@PathVariable Long userId) {
        return ApiResponse.ok(adminStaffService.getAccountRole(userId));
    }

    @PatchMapping("/accounts/{userId}/role")
    @Operation(summary = "Chuyển vai trò tài khoản")
    public ApiResponse<AdminAccountRoleResponse> changeRole(Authentication authentication, @PathVariable Long userId,
            @Valid @RequestBody AdminAccountRoleRequest request) {
        return ApiResponse.ok(adminStaffService.changeRole(authentication.getName(), userId, request));
    }

    @GetMapping
    @Operation(summary = "Tìm kiếm và phân trang nhân viên")
    public ApiResponse<PageResponse<AdminStaffResponse>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(adminStaffService.list(q, status, page, size));
    }

    @GetMapping("/{staffId}")
    @Operation(summary = "Xem chi tiết nhân viên")
    public ApiResponse<AdminStaffResponse> get(@PathVariable Long staffId) {
        return ApiResponse.ok(adminStaffService.get(staffId));
    }

    @PostMapping
    @Operation(summary = "Tạo tài khoản nhân viên")
    public ResponseEntity<ApiResponse<AdminStaffResponse>> create(@Valid @RequestBody AdminStaffCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(adminStaffService.create(request)));
    }

    @PutMapping("/{staffId}")
    @Operation(summary = "Cập nhật hồ sơ hoặc trạng thái nhân viên")
    public ApiResponse<AdminStaffResponse> update(@PathVariable Long staffId,
            @Valid @RequestBody AdminStaffUpdateRequest request) {
        return ApiResponse.ok(adminStaffService.update(staffId, request));
    }

    @DeleteMapping("/{staffId}")
    @Operation(summary = "Xóa vĩnh viễn tài khoản nhân viên chưa có dữ liệu nghiệp vụ liên quan")
    public ApiResponse<Void> delete(@PathVariable Long staffId) {
        adminStaffService.delete(staffId);
        return ApiResponse.ok("Đã xóa tài khoản nhân viên");
    }
}

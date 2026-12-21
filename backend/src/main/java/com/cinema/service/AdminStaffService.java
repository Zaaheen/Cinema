package com.cinema.service;

import com.cinema.common.PageResponse;
import com.cinema.dto.admin.staff.AdminAccountRoleResponse;
import com.cinema.dto.admin.staff.AdminAccountRoleRequest;
import com.cinema.dto.admin.staff.AdminStaffCreateRequest;
import com.cinema.dto.admin.staff.AdminStaffResponse;
import com.cinema.dto.admin.staff.AdminStaffUpdateRequest;
import com.cinema.entity.UserStatus;

public interface AdminStaffService {
    PageResponse<AdminStaffResponse> list(String query, UserStatus status, int page, int size);
    AdminStaffResponse get(Long staffId);
    AdminStaffResponse create(AdminStaffCreateRequest request);
    AdminStaffResponse update(Long staffId, AdminStaffUpdateRequest request);
    void lock(Long staffId);
    void delete(Long staffId);
    AdminAccountRoleResponse getAccountRole(Long userId);
    AdminAccountRoleResponse changeRole(String actorUsername, Long userId, AdminAccountRoleRequest request);
}

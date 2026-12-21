package com.cinema.dto.admin.staff;

import com.cinema.entity.User;

public record AdminAccountRoleResponse(Long id, String username, String fullName, String role, String status) {
    public static AdminAccountRoleResponse from(User user) {
        return new AdminAccountRoleResponse(user.getId(), user.getUsername(), user.getFullName(),
                user.getRole().getCode(), user.getStatus().name());
    }
}

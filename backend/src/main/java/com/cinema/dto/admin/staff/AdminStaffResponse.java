package com.cinema.dto.admin.staff;

import com.cinema.entity.User;
import java.time.Instant;

public record AdminStaffResponse(
        Long id,
        String username,
        String fullName,
        String email,
        String phone,
        String status,
        Instant createdAt,
        Instant updatedAt) {

    public static AdminStaffResponse from(User user) {
        return new AdminStaffResponse(user.getId(), user.getUsername(), user.getFullName(), user.getEmail(),
                user.getPhone(), user.getStatus().name(), user.getCreatedAt(), user.getUpdatedAt());
    }
}

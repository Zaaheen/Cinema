package com.cinema.dto.admin.staff;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminStaffCreateRequest(
        @NotBlank @Size(min = 3, max = 50) @Pattern(regexp = "^[a-zA-Z0-9._-]+$") String username,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank(message = "Vui lòng nhập họ và tên nhân viên.") @Size(max = 100) String fullName,
        @Email @Size(max = 255) String email,
        @Pattern(regexp = "^(0\\d{9,10})?$") @Size(max = 20) String phone) {
}

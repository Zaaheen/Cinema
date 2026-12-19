package com.cinema.dto.admin.staff;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record AdminAccountRoleRequest(
        @NotBlank @Pattern(regexp = "MEMBER|EMPLOYEE|ADMIN") String role) {
}

package com.cinema.dto.admin.room;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminRoomRequest(
        @NotBlank @Size(max = 50) String name,
        @NotBlank @Pattern(regexp = "ACTIVE|INACTIVE") String status) {
}

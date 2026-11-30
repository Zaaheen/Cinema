package com.cinema.dto.admin.room;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AdminSeatRequest(
        @NotBlank @Size(max = 5) @Pattern(regexp = "[A-Za-z]{1,5}") String rowLabel,
        @NotNull @Positive Integer seatNumber,
        @NotBlank @Pattern(regexp = "STANDARD|VIP") String seatType,
        @NotBlank @Pattern(regexp = "AVAILABLE|UNAVAILABLE") String status) {
}

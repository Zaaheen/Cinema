package com.cinema.dto.booking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record CheckoutRequest(
        List<@Valid ComboSelection> combos,
        @Positive Long promotionId,
        @Min(0) Integer pointsUsed) {
    public record ComboSelection(@NotNull @Positive Long comboId, @Min(0) @Max(10) int quantity) {}
}

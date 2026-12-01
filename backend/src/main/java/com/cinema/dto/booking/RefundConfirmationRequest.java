package com.cinema.dto.booking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record RefundConfirmationRequest(@NotNull BigDecimal amount,
        @NotBlank @Size(max = 120) String refundReference) {}

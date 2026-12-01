package com.cinema.dto.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ComboRequest(@NotBlank @Size(max = 255) String name,
        @Size(max = 2000) String description,
        @NotNull BigDecimal price,
        @Size(max = 500) String imageUrl,
        boolean active) {}

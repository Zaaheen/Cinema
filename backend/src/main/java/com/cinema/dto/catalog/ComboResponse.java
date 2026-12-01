package com.cinema.dto.catalog;

import com.cinema.entity.Combo;
import java.math.BigDecimal;

public record ComboResponse(Long id, String name, String description, BigDecimal price,
        String imageUrl, boolean active) {
    public static ComboResponse from(Combo combo) {
        return new ComboResponse(combo.getId(), combo.getName(), combo.getDescription(),
                combo.getPrice(), combo.getImageUrl(), combo.isActive());
    }
}

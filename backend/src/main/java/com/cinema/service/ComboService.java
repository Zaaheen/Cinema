package com.cinema.service;

import com.cinema.dto.catalog.ComboRequest;
import com.cinema.dto.catalog.ComboResponse;
import com.cinema.entity.Combo;
import com.cinema.exception.BusinessException;
import com.cinema.repository.ComboRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComboService {
    private final ComboRepository combos;
    public ComboService(ComboRepository combos) { this.combos = combos; }

    @Transactional(readOnly = true)
    public List<ComboResponse> published() {
        return combos.findByActiveTrueOrderByIdAsc().stream().map(ComboResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ComboResponse> all() {
        return combos.findAll(Sort.by("id")).stream().map(ComboResponse::from).toList();
    }

    @Transactional
    public ComboResponse create(ComboRequest request) {
        validate(request);
        Combo combo = new Combo();
        combo.setSourceKey("admin-" + UUID.randomUUID());
        apply(combo, request);
        return ComboResponse.from(combos.save(combo));
    }

    @Transactional
    public ComboResponse update(Long id, ComboRequest request) {
        validate(request);
        Combo combo = combos.findById(id).orElseThrow(() -> BusinessException.notFound("COMBO_NOT_FOUND"));
        apply(combo, request);
        return ComboResponse.from(combo);
    }

    private static void validate(ComboRequest request) {
        if (request.price().signum() <= 0 || request.price().stripTrailingZeros().scale() > 0) {
            throw BusinessException.badRequest("COMBO_PRICE_MUST_BE_POSITIVE_INTEGER_VND");
        }
    }

    private static void apply(Combo combo, ComboRequest request) {
        combo.setName(request.name().trim());
        combo.setDescription(request.description());
        combo.setPrice(request.price());
        combo.setImageUrl(request.imageUrl());
        combo.setActive(request.active());
    }
}

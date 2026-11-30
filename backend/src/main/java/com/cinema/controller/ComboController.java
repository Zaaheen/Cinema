package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.dto.catalog.ComboRequest;
import com.cinema.dto.catalog.ComboResponse;
import com.cinema.service.ComboService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Combo", description = "Danh mục combo/nước và quản trị giá niêm yết")
public class ComboController {
    private final ComboService service;
    public ComboController(ComboService service) { this.service = service; }

    @GetMapping("/combos")
    @Operation(summary = "Combo/nước đang bán")
    public ApiResponse<List<ComboResponse>> published() { return ApiResponse.ok(service.published()); }

    @GetMapping("/admin/combos")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Danh mục combo cho admin")
    public ApiResponse<List<ComboResponse>> all() { return ApiResponse.ok(service.all()); }

    @PostMapping("/admin/combos")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo combo/nước")
    public ApiResponse<ComboResponse> create(@Valid @RequestBody ComboRequest request) {
        return ApiResponse.ok(service.create(request));
    }

    @PutMapping("/admin/combos/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Sửa hoặc ngừng bán combo/nước")
    public ApiResponse<ComboResponse> update(@PathVariable Long id, @Valid @RequestBody ComboRequest request) {
        return ApiResponse.ok(service.update(id, request));
    }
}

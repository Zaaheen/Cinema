package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.dto.booking.PointSummaryResponse;
import com.cinema.service.PointLedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/members/me/points")
@PreAuthorize("hasRole('MEMBER')")
@Tag(name = "Điểm thành viên", description = "Số dư khả dụng, nợ điểm và lịch sử của chính mình")
public class MemberPointsController {
    private final PointLedgerService points;
    public MemberPointsController(PointLedgerService points) {
        this.points = points;
    }

    @GetMapping
    @Operation(summary = "Xem điểm và tỷ lệ quy đổi được duyệt")
    public ApiResponse<PointSummaryResponse> mine(Authentication auth) {
        return ApiResponse.ok(points.summary(auth.getName()));
    }
}

package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.dto.booking.AdminCancelRequest;
import com.cinema.dto.booking.CancellationResponse;
import com.cinema.dto.booking.RefundConfirmationRequest;
import com.cinema.service.BookingCancellationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/bookings")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Hủy và hoàn tiền", description = "Admin hủy thay, đối soát hoàn VNPAY thủ công")
public class AdminBookingCancellationController {
    private final BookingCancellationService service;
    public AdminBookingCancellationController(BookingCancellationService service) { this.service = service; }

    @GetMapping("/refunds/pending")
    @Operation(summary = "Danh sách đơn chờ xác nhận hoàn tiền thủ công")
    public ApiResponse<List<CancellationResponse>> pendingRefunds() {
        return ApiResponse.ok(service.pendingRefunds());
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Admin hủy đơn trước mốc 2 giờ và ghi lý do")
    public ApiResponse<CancellationResponse> cancel(Authentication auth, @PathVariable Long id,
            @Valid @RequestBody AdminCancelRequest request) {
        return ApiResponse.ok(service.cancelByAdmin(auth.getName(), id, request.reason()));
    }

    @PostMapping("/{id}/refund-confirmation")
    @Operation(summary = "Xác nhận hoàn tiền sau khi admin đã hoàn thủ công")
    public ApiResponse<CancellationResponse> confirmRefund(Authentication auth, @PathVariable Long id,
            @Valid @RequestBody RefundConfirmationRequest request) {
        return ApiResponse.ok(service.confirmRefund(auth.getName(), id, request));
    }
}

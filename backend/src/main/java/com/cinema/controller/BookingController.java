package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.dto.booking.BookingResponse;
import com.cinema.dto.booking.CreateBookingRequest;
import com.cinema.dto.booking.TicketResponse;
import com.cinema.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('MEMBER')")
@Tag(name = "Đặt vé", description = "Giữ ghế, xem đơn và vé của thành viên")
public class BookingController {
    private final BookingService service;

    public BookingController(BookingService service) { this.service = service; }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo đơn và giữ ghế tối đa 5 phút")
    public ApiResponse<BookingResponse> create(Authentication auth, @Valid @RequestBody CreateBookingRequest request) {
        return ApiResponse.ok(service.create(auth.getName(), request));
    }

    @GetMapping("/bookings/{id}")
    @Operation(summary = "Xem đơn của mình")
    public ApiResponse<BookingResponse> get(Authentication auth, @PathVariable Long id) {
        return ApiResponse.ok(service.get(auth.getName(), id));
    }

    @GetMapping("/members/me/bookings")
    @Operation(summary = "Xem lịch sử đơn của mình")
    public ApiResponse<List<BookingResponse>> mine(Authentication auth) {
        return ApiResponse.ok(service.mine(auth.getName()));
    }

    @GetMapping("/bookings/{id}/tickets")
    @Operation(summary = "Xem vé đã phát hành của đơn")
    public ApiResponse<List<TicketResponse>> tickets(Authentication auth, @PathVariable Long id) {
        return ApiResponse.ok(service.tickets(auth.getName(), id));
    }
}

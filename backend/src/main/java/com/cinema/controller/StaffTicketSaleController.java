
package com.cinema.controller;

import com.cinema.dto.booking.BookingResponse;
import com.cinema.dto.booking.CreateCounterSaleRequest;
import com.cinema.dto.payment.CreatePaymentResponse;
import com.cinema.dto.booking.CheckoutRequest;
import com.cinema.service.BookingService;
import com.cinema.service.VnpayPaymentService;
import com.cinema.service.BookingCheckoutService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;

@RestController
@RequestMapping("/api/v1/staff/ticket-sales")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
public class StaffTicketSaleController {

    private final BookingService bookingService;
    private final VnpayPaymentService vnpayPaymentService;
    private final BookingCheckoutService bookingCheckoutService;

    public StaffTicketSaleController(
            BookingService bookingService,
            VnpayPaymentService vnpayPaymentService,
            BookingCheckoutService bookingCheckoutService) {

        this.bookingService = bookingService;
        this.vnpayPaymentService = vnpayPaymentService;
        this.bookingCheckoutService = bookingCheckoutService;
    }

    // API 1: Nhân viên tạo đơn và giữ ghế trong 5 phút.
    @PostMapping("/holds")
    public BookingResponse createHold(
            Authentication authentication,
            @Valid @RequestBody CreateCounterSaleRequest request) {

        return bookingService.createCounterSale(
                authentication.getName(),
                request
        );
    }

    // API 2: Nhân viên xác nhận bán vé và thanh toán CASH.
    @PostMapping("/{bookingId}/confirm")
    public BookingResponse confirmSale(
            Authentication authentication,
            @PathVariable Long bookingId) {

        return bookingService.confirmCounterSale(
                authentication.getName(),
                bookingId
        );
    }

    // API 3: Tra cứu thông tin đơn bán vé tại quầy.
    @GetMapping("/{bookingId}")
    public BookingResponse getSale(
            Authentication authentication,
            @PathVariable Long bookingId) {

        return bookingService.getCounterSale(
                authentication.getName(),
                bookingId
        );
    }

    // API 4: Tạo đường dẫn thanh toán VNPAY cho đơn bán tại quầy.
    @PostMapping("/{bookingId}/vnpay/create")
    public CreatePaymentResponse createVnpayPayment(
            Authentication authentication,
            @PathVariable Long bookingId,
            HttpServletRequest request) {

        return vnpayPaymentService.createCounter(
                authentication.getName(),
                bookingId,
                request.getRemoteAddr()
        );
    }
    // API: Cập nhật combo, khuyến mãi và điểm cho đơn bán tại quầy.
    @PutMapping("/{bookingId}/checkout")
    public BookingResponse updateCheckout(
            Authentication authentication,
            @PathVariable Long bookingId,
            @Valid @RequestBody CheckoutRequest request) {

        return bookingCheckoutService.updateCounter(
                authentication.getName(),
                bookingId,
                request
        );
    }
}

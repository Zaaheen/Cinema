package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.config.VnpayProperties;
import com.cinema.dto.payment.CreatePaymentRequest;
import com.cinema.dto.payment.CreatePaymentResponse;
import com.cinema.dto.payment.PaymentStatusResponse;
import com.cinema.service.VnpayCallbackService;
import com.cinema.service.VnpayPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "VNPAY Sandbox", description = "Tạo giao dịch, tra cứu và tiếp nhận callback VNPAY")
public class VnpayPaymentController {
    private final VnpayPaymentService payments;
    private final VnpayCallbackService callback;
    private final VnpayProperties properties;

    public VnpayPaymentController(VnpayPaymentService payments, VnpayCallbackService callback,
            VnpayProperties properties) {
        this.payments = payments;
        this.callback = callback;
        this.properties = properties;
    }

    @PostMapping("/vnpay/create")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Tạo payment attempt VNPAY từ booking của thành viên")
    public ApiResponse<CreatePaymentResponse> create(Authentication auth, @Valid @RequestBody CreatePaymentRequest body,
            HttpServletRequest request) {
        return ApiResponse.ok(payments.create(auth.getName(), body.bookingId(), request.getRemoteAddr()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Xem trạng thái payment của mình")
    public ApiResponse<PaymentStatusResponse> status(Authentication auth, @PathVariable Long id) {
        return ApiResponse.ok(payments.get(auth.getName(), id));
    }

    @GetMapping("/vnpay/ipn")
    @Operation(summary = "IPN server-to-server từ VNPAY")
    public VnpayCallbackService.IpnResult ipn(@RequestParam MultiValueMap<String, String> query) {
        Map<String, String> params = singleValues(query);
        if (params == null) return new VnpayCallbackService.IpnResult("97", "Duplicate parameter");
        try {
            return callback.ipn(params);
        } catch (DataIntegrityViolationException ex) {
            return new VnpayCallbackService.IpnResult("99", "Database conflict");
        }
    }

    @GetMapping("/vnpay/return")
    @Operation(summary = "Xác minh browser return, cập nhật giao dịch và chuyển về trang kết quả")
    public ResponseEntity<Void> result(@RequestParam MultiValueMap<String, String> query) {
        Map<String, String> params = singleValues(query);
        String paymentId = params == null ? null : callback.processReturn(params);
        String base = properties.frontendResultUrl().toString();
        String delimiter = base.contains("?") ? "&" : "?";
        URI location = URI.create(base + delimiter + (paymentId == null
                ? "error=invalid_response" : "paymentId=" + paymentId));
        return ResponseEntity.status(HttpStatus.FOUND).location(location).build();
    }

    private static Map<String, String> singleValues(MultiValueMap<String, String> query) {
        Map<String, String> result = new HashMap<>();
        for (Map.Entry<String, java.util.List<String>> entry : query.entrySet()) {
            if (entry.getValue().size() != 1) {
                return null;
            }
            result.put(entry.getKey(), entry.getValue().getFirst());
        }
        return result;
    }
}

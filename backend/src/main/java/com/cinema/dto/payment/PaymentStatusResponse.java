package com.cinema.dto.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentStatusResponse(Long paymentId, Long bookingId, String bookingCode, String status,
        String bookingStatus, BigDecimal amount, String currency, String transactionNo,
        String responseCode, Instant paidAt, Instant expiresAt, boolean ticketsIssued) {}

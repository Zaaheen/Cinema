package com.cinema.dto.payment;

import java.time.Instant;

public record CreatePaymentResponse(Long paymentId, Long bookingId, String status, String paymentUrl, Instant expiresAt) {}

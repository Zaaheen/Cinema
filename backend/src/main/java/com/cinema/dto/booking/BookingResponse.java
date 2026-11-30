package com.cinema.dto.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record BookingResponse(
        Long id,
        String bookingCode,
        String status,
        Long showtimeId,
        String movieTitle,
        String posterUrl,
        String roomName,
        Instant startsAt,
        Instant expiresAt,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal comboSubtotal,
        int pointsUsed,
        BigDecimal pointsDiscountAmount,
        BigDecimal totalAmount,
        Long promotionId,
        List<ComboItem> combos,
        String latestPaymentStatus,
        boolean requiresPaymentReconciliation,
        List<SeatItem> seats) {
    public record SeatItem(Long id, String label, String seatType, BigDecimal unitPrice, String status) {}
    public record ComboItem(Long comboId, String name, int quantity, BigDecimal unitPrice) {}
}

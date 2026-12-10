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

        List<SeatItem> seats,

        // Thông tin phục vụ bán vé tại quầy.
        String channel,
        String employeeName,
        String latestPaymentMethod,
        List<TicketItem> tickets

) {

    // Thông tin ghế trong đơn đặt vé.
    public record SeatItem(
            Long id,
            String label,
            String seatType,
            BigDecimal unitPrice,
            String status
    ) {
    }

    // Thông tin combo đã mua.
    public record ComboItem(
            Long id,
            String name,
            int quantity,
            BigDecimal unitPrice
    ) {
    }

    // Thông tin vé đã phát hành.
    public record TicketItem(
            Long id,
            String ticketCode,
            String seatLabel,
            String status,
            Instant issuedAt
    ) {
    }
}
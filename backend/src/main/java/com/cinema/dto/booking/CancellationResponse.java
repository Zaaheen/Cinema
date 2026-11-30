package com.cinema.dto.booking;

import com.cinema.entity.BookingCancellation;
import java.math.BigDecimal;
import java.time.Instant;

public record CancellationResponse(Long bookingId, String bookingStatus, String refundStatus,
        BigDecimal refundAmount, Instant cancelledAt, Instant refundConfirmedAt,
        String reason, String refundReference) {
    public static CancellationResponse from(BookingCancellation cancellation, String bookingStatus) {
        return new CancellationResponse(cancellation.getBookingId(), bookingStatus,
                cancellation.getRefundStatus(), cancellation.getRefundAmount(), cancellation.getCancelledAt(),
                cancellation.getRefundConfirmedAt(), cancellation.getReason(), cancellation.getRefundReference());
    }
}

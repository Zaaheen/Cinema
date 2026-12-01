package com.cinema.dto.booking;

import com.cinema.entity.PointTransaction;
import java.time.Instant;
import java.util.List;

public record PointSummaryResponse(long availablePoints, long pendingRefundPoints, long debtPoints,
        int earnVndPerPoint, int redeemVndPerPoint, int maxRedeemPercent,
        List<Entry> history) {
    public record Entry(Long id, Long bookingId, String type, int points, String description, Instant createdAt) {
        public static Entry from(PointTransaction transaction) {
            return new Entry(transaction.getId(), transaction.getBooking() == null ? null
                    : transaction.getBooking().getId(), transaction.getType(), transaction.getPoints(),
                    transaction.getDescription(), transaction.getCreatedAt());
        }
    }
}

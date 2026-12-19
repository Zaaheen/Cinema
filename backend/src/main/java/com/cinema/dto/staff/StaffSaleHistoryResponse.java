
package com.cinema.dto.staff;

import java.math.BigDecimal;
import java.time.Instant;

public record StaffSaleHistoryResponse(

        // Thông tin đơn hàng.
        Long bookingId,
        String bookingCode,
        String bookingStatus,

        // Thông tin phim và suất chiếu.
        String movieTitle,
        String roomName,
        Instant showtimeStartsAt,

        // Thông tin nhân viên.
        String createdByEmployeeName,
        String confirmedByEmployeeName,

        // Thời gian tạo và xác nhận.
        Instant createdAt,
        Instant confirmedAt,

        // Thông tin thanh toán.
        String paymentMethod,
        String paymentStatus,
        BigDecimal totalAmount

) {
}

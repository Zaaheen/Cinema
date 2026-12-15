package com.cinema.dto.staff;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Dữ liệu check-in và in vé tại quầy.
 *
 * <p>Đây là DTO chỉ đọc: check-in tại quầy xác minh đơn và trả bộ vé đã phát
 * hành để in. Trạng thái vé không thay đổi; việc chuyển {@code ISSUED} sang
 * {@code CHECKED_IN} tại cổng vẫn là TBD.</p>
 */
public record CheckInResponse(
        Long bookingId,
        String bookingCode,
        String bookingStatus,
        String channel,
        String movieTitle,
        String roomName,
        Instant startsAt,
        Instant endsAt,
        String memberName,
        BigDecimal totalAmount,
        int ticketCount,
        List<TicketItem> tickets,
        CheckInWindow window,
        boolean checkInOpen
) {

    public record TicketItem(
            Long id,
            String ticketCode,
            String seatLabel,
            String seatType,
            String status,
            Instant issuedAt
    ) {
    }

    /**
     * Biên cửa sổ check-in; {@code null} nghĩa là không giới hạn theo cấu hình.
     */
    public record CheckInWindow(Instant opensAt, Instant closesAt) {
    }
}

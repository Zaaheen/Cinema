
package com.cinema.service;

import com.cinema.dto.booking.TicketResponse;
import com.cinema.entity.Ticket;
import com.cinema.exception.BusinessException;
import com.cinema.repository.TicketRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketCheckInService {

    private final TicketRepository tickets;

    public TicketCheckInService(TicketRepository tickets) {
        this.tickets = tickets;
    }

    @Transactional
    public TicketResponse checkIn(String ticketCode) {

        // 1. Tìm vé bằng mã QR.
        Ticket ticket = tickets.findByTicketCode(ticketCode)
                .orElseThrow(() ->
                        BusinessException.notFound("TICKET_NOT_FOUND"));

        // 2. Chỉ vé đã phát hành mới được check-in.
        if (!"ISSUED".equals(ticket.getStatus())) {
            throw BusinessException.conflict("TICKET_NOT_VALID_FOR_CHECK_IN");
        }

        // 3. Đánh dấu vé đã sử dụng.
        ticket.setStatus("CHECKED_IN");
        ticket.setCheckedInAt(Instant.now());

        // 4. Lưu trạng thái mới.
        tickets.save(ticket);

        // 5. Lấy thông tin ghế.
        String seatLabel = ticket.getBookingSeat()
                .getSeat()
                .getRowLabel()
                + ticket.getBookingSeat()
                .getSeat()
                .getSeatNumber();

        // 6. Trả kết quả.
        return new TicketResponse(
                ticket.getId(),
                ticket.getTicketCode(),
                seatLabel,
                ticket.getStatus(),
                ticket.getIssuedAt()
        );
    }
}

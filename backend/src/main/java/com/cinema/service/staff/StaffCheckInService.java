package com.cinema.service.staff;

import com.cinema.config.CheckInProperties;
import com.cinema.dto.staff.CheckInResponse;
import com.cinema.entity.Booking;
import com.cinema.entity.Seat;
import com.cinema.entity.Showtime;
import com.cinema.entity.Ticket;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.TicketRepository;
import com.cinema.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ check-in tại quầy.
 *
 * <p>Check-in tại quầy chỉ xác minh đơn đã thanh toán và trả danh sách vé đã
 * phát hành để nhân viên in. Service không thay đổi trạng thái vé:
 * {@code ISSUED -> CHECKED_IN} tại cổng vẫn là TBD theo API contract.</p>
 */
@Service
@Transactional(readOnly = true)
public class StaffCheckInService {

    private static final String BOOKING_CODE_PATTERN = "(?i)^CB[0-9a-f]{18}$";

    private final BookingRepository bookings;
    private final TicketRepository tickets;
    private final UserRepository users;
    private final CheckInProperties properties;

    public StaffCheckInService(
            BookingRepository bookings,
            TicketRepository tickets,
            UserRepository users,
            CheckInProperties properties) {
        this.bookings = bookings;
        this.tickets = tickets;
        this.users = users;
        this.properties = properties;
    }

    /**
     * Tra cứu đơn theo mã đơn. Không thay đổi dữ liệu.
     */
    public CheckInResponse lookup(String username, String bookingCode) {
        requireStaff(username);
        return response(findBooking(bookingCode), Instant.now());
    }

    /**
     * Xác nhận check-in và trả bộ vé để in.
     *
     * <p>Thao tác idempotent vì không ghi dữ liệu: gọi lặp lại trả cùng danh
     * sách vé, không tạo vé trùng và không đổi trạng thái vé.</p>
     */
    public CheckInResponse confirm(String username, String bookingCode) {
        requireStaff(username);

        Booking booking = findBooking(bookingCode);
        CheckInResponse response = response(booking, Instant.now());

        if (!"PAID".equals(booking.getStatus())) {
            throw BusinessException.conflict("BOOKING_NOT_PAID");
        }

        if (!response.checkInOpen()) {
            throw BusinessException.conflict("CHECK_IN_NOT_OPEN");
        }

        boolean hasPrintableTicket = response.tickets().stream()
                .anyMatch(ticket -> "ISSUED".equals(ticket.status()));

        if (!hasPrintableTicket) {
            throw BusinessException.conflict("NO_PRINTABLE_TICKETS");
        }

        return response;
    }

    private Booking findBooking(String bookingCode) {
        String normalized = bookingCode == null ? "" : bookingCode.trim();

        if (!normalized.matches(BOOKING_CODE_PATTERN)) {
            throw BusinessException.badRequest("INVALID_BOOKING_CODE");
        }

        return bookings.findByBookingCodeIgnoreCase(normalized)
                .orElseThrow(() -> BusinessException.notFound("BOOKING_NOT_FOUND"));
    }

    private void requireStaff(String username) {
        User employee = users.findByUsername(username)
                .orElseThrow(() -> BusinessException.forbidden("EMPLOYEE_NOT_FOUND"));

        if (employee.getStatus() != UserStatus.ACTIVE) {
            throw BusinessException.forbidden("EMPLOYEE_ACCOUNT_NOT_ACTIVE");
        }

        String roleCode = employee.getRole() == null
                ? null
                : employee.getRole().getCode();

        if (!"EMPLOYEE".equals(roleCode) && !"ADMIN".equals(roleCode)) {
            throw BusinessException.forbidden("EMPLOYEE_ROLE_REQUIRED");
        }
    }

    private CheckInResponse response(Booking booking, Instant now) {
        Showtime showtime = booking.getShowtime();

        List<CheckInResponse.TicketItem> ticketItems =
                tickets.findByBookingSeatBookingIdOrderByIdAsc(booking.getId())
                        .stream()
                        .filter(ticket -> !"CANCELLED".equals(ticket.getStatus()))
                        .map(this::ticketItem)
                        .toList();

        Duration openBefore = properties.getOpenBefore();
        Duration closeAfterStart = properties.getCloseAfterStart();

        Instant opensAt = openBefore == null || openBefore.isZero()
                ? null
                : showtime.getStartsAt().minus(openBefore);

        Instant closesAt = closeAfterStart == null || closeAfterStart.isZero()
                ? null
                : showtime.getStartsAt().plus(closeAfterStart);

        boolean checkInOpen = (opensAt == null || !now.isBefore(opensAt))
                && (closesAt == null || !now.isAfter(closesAt));

        String memberName = booking.getMember() == null
                || booking.getMember().getUser() == null
                ? null
                : booking.getMember().getUser().getFullName();

        return new CheckInResponse(
                booking.getId(),
                booking.getBookingCode(),
                booking.getStatus(),
                booking.getChannel(),
                showtime.getMovie().getTitle(),
                showtime.getRoom().getName(),
                showtime.getStartsAt(),
                showtime.getEndsAt(),
                memberName,
                booking.getTotalAmount(),
                ticketItems.size(),
                ticketItems,
                new CheckInResponse.CheckInWindow(opensAt, closesAt),
                checkInOpen
        );
    }

    private CheckInResponse.TicketItem ticketItem(Ticket ticket) {
        Seat seat = ticket.getBookingSeat().getSeat();

        return new CheckInResponse.TicketItem(
                ticket.getId(),
                ticket.getTicketCode(),
                seat.getRowLabel() + seat.getSeatNumber(),
                seat.getSeatType(),
                ticket.getStatus(),
                ticket.getIssuedAt()
        );
    }
}

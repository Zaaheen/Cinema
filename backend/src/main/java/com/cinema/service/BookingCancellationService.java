package com.cinema.service;

import com.cinema.dto.booking.CancellationResponse;
import com.cinema.dto.booking.RefundConfirmationRequest;
import com.cinema.entity.Booking;
import com.cinema.entity.BookingCancellation;
import com.cinema.entity.BookingSeat;
import com.cinema.entity.Payment;
import com.cinema.entity.Ticket;
import com.cinema.entity.User;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingCancellationRepository;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.BookingSeatRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.TicketRepository;
import com.cinema.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingCancellationService {
    private final BookingRepository bookings;
    private final BookingCancellationRepository cancellations;
    private final BookingSeatRepository bookingSeats;
    private final TicketRepository tickets;
    private final PaymentRepository payments;
    private final UserRepository users;
    private final PointLedgerService points;

    public BookingCancellationService(BookingRepository bookings, BookingCancellationRepository cancellations,
            BookingSeatRepository bookingSeats, TicketRepository tickets, PaymentRepository payments,
            UserRepository users, PointLedgerService points) {
        this.bookings = bookings;
        this.cancellations = cancellations;
        this.bookingSeats = bookingSeats;
        this.tickets = tickets;
        this.payments = payments;
        this.users = users;
        this.points = points;
    }


    @Transactional
    public CancellationResponse cancelByMember(String username, Long bookingId) {
        Booking booking = locked(bookingId);

        if (!"ONLINE".equals(booking.getChannel())
                || booking.getMember() == null
                || booking.getMember().getUser() == null
                || !booking.getMember().getUser().getUsername().equals(username)) {

            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        return cancel(booking, booking.getMember().getUser(), null);
    }


    @Transactional
    public CancellationResponse cancelByAdmin(String username, Long bookingId, String reason) {
        Booking booking = locked(bookingId);
        User admin = users.findByUsername(username).orElseThrow();
        return cancel(booking, admin, reason.trim());
    }


    @Transactional(readOnly = true)
    public CancellationResponse getForMember(String username, Long bookingId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> BusinessException.notFound("BOOKING_NOT_FOUND"));

        if (!"ONLINE".equals(booking.getChannel())
                || booking.getMember() == null
                || booking.getMember().getUser() == null
                || !booking.getMember().getUser().getUsername().equals(username)) {

            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        return CancellationResponse.from(cancellation(bookingId), booking.getStatus());
    }


    @Transactional(readOnly = true)
    public List<CancellationResponse> pendingRefunds() {
        return cancellations.findByRefundStatusOrderByCancelledAtAsc("PENDING").stream()
                .map(item -> CancellationResponse.from(item, item.getBooking().getStatus())).toList();
    }

    @Transactional
    public CancellationResponse confirmRefund(String username, Long bookingId, RefundConfirmationRequest request) {
        Booking booking = locked(bookingId);
        BookingCancellation cancellation = cancellation(bookingId);
        if ("CONFIRMED".equals(cancellation.getRefundStatus())) {
            if (cancellation.getRefundAmount().compareTo(request.amount()) == 0
                    && cancellation.getRefundReference().equals(request.refundReference().trim())) {
                return CancellationResponse.from(cancellation, booking.getStatus());
            }
            throw BusinessException.conflict("REFUND_ALREADY_CONFIRMED");
        }
        if (!"REFUND_PENDING".equals(booking.getStatus()) || !"PENDING".equals(cancellation.getRefundStatus())) {
            throw BusinessException.conflict("REFUND_NOT_PENDING");
        }
        if (request.amount().compareTo(cancellation.getRefundAmount()) != 0) {
            throw BusinessException.conflict("REFUND_AMOUNT_MISMATCH");
        }
        Payment payment = successfulPayment(bookingId);
        if (booking.getMember() != null) {
            points.reverseAfterRefund(booking);
        }
        payment.setStatus("REFUNDED");
        booking.setStatus("REFUNDED");
        cancellation.setRefundStatus("CONFIRMED");
        cancellation.setRefundConfirmedAt(Instant.now());
        cancellation.setRefundConfirmedBy(users.findByUsername(username).orElseThrow());
        cancellation.setRefundReference(request.refundReference().trim());
        return CancellationResponse.from(cancellation, booking.getStatus());
    }

    private CancellationResponse cancel(Booking booking, User actor, String reason) {
        BookingCancellation existing = cancellations.findById(booking.getId()).orElse(null);
        if (existing != null) return CancellationResponse.from(existing, booking.getStatus());
        Instant now = Instant.now();
        if (!now.isBefore(booking.getShowtime().getStartsAt().minus(Duration.ofHours(2)))) {
            throw BusinessException.conflict("LATE_CANCELLATION_POLICY_TBD");
        }
        if (!List.of("PENDING_PAYMENT", "PAID").contains(booking.getStatus())) {
            throw BusinessException.conflict("BOOKING_NOT_CANCELLABLE");
        }
        boolean paid = "PAID".equals(booking.getStatus());

        boolean hasMember = booking.getMember() != null;

        if (paid && hasMember) {
            points.lockMember(booking.getMember().getId());
        }
        if (payments.existsByBookingIdAndStatus(booking.getId(), "RECONCILIATION_REQUIRED")) {
            throw BusinessException.conflict("PAYMENT_RECONCILIATION_REQUIRED");
        }
        BigDecimal amount = paid ? successfulPayment(booking.getId()).getAmount() : BigDecimal.ZERO;
        for (Ticket ticket : tickets.findByBookingSeatBookingIdOrderByIdAsc(booking.getId())) {
            if ("CHECKED_IN".equals(ticket.getStatus())) {
                throw BusinessException.conflict("TICKET_ALREADY_USED");
            }
            ticket.setStatus("CANCELLED");
        }
        for (BookingSeat seat : bookingSeats.findByBookingIdOrderByIdAsc(booking.getId())) {
            if (List.of("HELD", "CONFIRMED").contains(seat.getStatus())) seat.setStatus("CANCELLED");
        }
        booking.setStatus(paid ? "REFUND_PENDING" : "CANCELLED");
        BookingCancellation cancellation = new BookingCancellation();
        cancellation.setBookingId(booking.getId());
        cancellation.setCancelledBy(actor);
        cancellation.setReason(reason);
        cancellation.setCancelledAt(now);
        cancellation.setRefundAmount(amount);
        cancellation.setRefundStatus(paid ? "PENDING" : "NOT_REQUIRED");
        cancellations.save(cancellation);
        return CancellationResponse.from(cancellation, booking.getStatus());
    }

    private Booking locked(Long id) {
        return bookings.findByIdForUpdate(id).orElseThrow(() -> BusinessException.notFound("BOOKING_NOT_FOUND"));
    }

    private BookingCancellation cancellation(Long id) {
        return cancellations.findById(id).orElseThrow(() -> BusinessException.notFound("CANCELLATION_NOT_FOUND"));
    }

    private Payment successfulPayment(Long bookingId) {
        return payments.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(bookingId, "SUCCESS")
                .orElseThrow(() -> BusinessException.conflict("SUCCESSFUL_PAYMENT_NOT_FOUND"));
    }
}

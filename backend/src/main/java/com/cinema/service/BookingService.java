package com.cinema.service;

import com.cinema.dto.booking.BookingResponse;
import com.cinema.dto.booking.CreateBookingRequest;
import com.cinema.dto.booking.TicketResponse;
import com.cinema.entity.Booking;
import com.cinema.entity.BookingSeat;
import com.cinema.entity.Member;
import com.cinema.entity.Seat;
import com.cinema.entity.Showtime;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.BookingSeatRepository;
import com.cinema.repository.BookingComboRepository;
import com.cinema.repository.BookingPromotionRepository;
import com.cinema.repository.MemberRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.SeatRepository;
import com.cinema.repository.ShowtimeRepository;
import com.cinema.repository.TicketRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {
    private final BookingRepository bookings;
    private final BookingSeatRepository bookingSeats;
    private final BookingComboRepository bookingCombos;
    private final BookingPromotionRepository bookingPromotions;
    private final MemberRepository members;
    private final SeatRepository seats;
    private final ShowtimeRepository showtimes;
    private final TicketRepository tickets;
    private final PaymentRepository payments;
    private final PricingService pricing;

    public BookingService(BookingRepository bookings, BookingSeatRepository bookingSeats,
            BookingComboRepository bookingCombos, BookingPromotionRepository bookingPromotions, MemberRepository members,
            SeatRepository seats, ShowtimeRepository showtimes, TicketRepository tickets, PaymentRepository payments,
            PricingService pricing) {
        this.bookings = bookings;
        this.bookingSeats = bookingSeats;
        this.bookingCombos = bookingCombos;
        this.bookingPromotions = bookingPromotions;
        this.members = members;
        this.seats = seats;
        this.showtimes = showtimes;
        this.tickets = tickets;
        this.payments = payments;
        this.pricing = pricing;
    }

    @Transactional
    public BookingResponse create(String username, CreateBookingRequest request) {
        if (request.seatIds().size() != new HashSet<>(request.seatIds()).size()) {
            throw BusinessException.badRequest("DUPLICATE_SEAT_ID");
        }
        Showtime showtime = showtimes.findByIdForUpdate(request.showtimeId())
                .orElseThrow(() -> BusinessException.notFound("SHOWTIME_NOT_FOUND"));
        Instant now = Instant.now();
        Instant salesClose = showtime.getStartsAt().minus(Duration.ofMinutes(30));
        if (!"SCHEDULED".equals(showtime.getStatus()) || !"ACTIVE".equals(showtime.getRoom().getStatus())
                || !Set.of("NOW_SHOWING", "COMING_SOON").contains(showtime.getMovie().getStatus())
                || !now.isBefore(salesClose)) {
            throw BusinessException.conflict("SHOWTIME_NOT_BOOKABLE");
        }
        expireHolds(showtime.getId(), now);
        Member member = members.findByUserUsername(username)
                .orElseThrow(() -> BusinessException.forbidden("MEMBER_REQUIRED"));
        List<Seat> selected = seats.findAllById(request.seatIds());
        if (selected.size() != request.seatIds().size() || selected.stream().anyMatch(seat ->
                !seat.getRoom().getId().equals(showtime.getRoom().getId()) || !"AVAILABLE".equals(seat.getStatus()))) {
            throw BusinessException.conflict("SEAT_NOT_AVAILABLE");
        }
        Booking booking = new Booking();
        booking.setBookingCode("CB" + UUID.randomUUID().toString().replace("-", "").substring(0, 18));
        booking.setMember(member);
        booking.setShowtime(showtime);
        booking.setStatus("PENDING_PAYMENT");
        booking.setDiscountAmount(BigDecimal.ZERO);
        booking.setPointsUsed(0);
        booking.setExpiresAt(now.plus(Duration.ofMinutes(5)).isBefore(salesClose)
                ? now.plus(Duration.ofMinutes(5)) : salesClose);
        BigDecimal total = BigDecimal.ZERO;
        Map<Long, BigDecimal> priceSnapshot = new HashMap<>();
        for (Seat seat : selected) {
            BigDecimal unitPrice = pricing.resolveSeatPrice(showtime, seat).amount();
            priceSnapshot.put(seat.getId(), unitPrice);
            total = total.add(unitPrice);
        }
        if (total.signum() <= 0) {
            throw BusinessException.conflict("BOOKING_AMOUNT_NOT_PAYABLE");
        }
        try {
            VnpayAmount.encode(total);
        } catch (IllegalArgumentException ex) {
            throw BusinessException.conflict("BOOKING_AMOUNT_NOT_PAYABLE");
        }
        booking.setSubtotal(total);
        booking.setTotalAmount(total);
        bookings.save(booking);
        try {
            for (Seat seat : selected) {
                BookingSeat held = new BookingSeat();
                held.setBooking(booking);
                held.setShowtime(showtime);
                held.setSeat(seat);
                held.setUnitPrice(priceSnapshot.get(seat.getId()));
                held.setStatus("HELD");
                bookingSeats.save(held);
            }
            bookingSeats.flush();
        } catch (DataIntegrityViolationException ex) {
            throw BusinessException.conflict("SEAT_ALREADY_HELD");
        }
        return response(booking);
    }

    @Transactional(readOnly = true)
    public BookingResponse get(String username, Long id) {
        return response(owned(username, id));
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> mine(String username) {
        return bookings.findByMemberUserUsernameOrderByCreatedAtDesc(username).stream().map(this::response).toList();
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> tickets(String username, Long id) {
        owned(username, id);
        return tickets.findByBookingSeatBookingIdOrderByIdAsc(id).stream().map(ticket -> {
            Seat seat = ticket.getBookingSeat().getSeat();
            return new TicketResponse(ticket.getId(), ticket.getTicketCode(),
                    seat.getRowLabel() + seat.getSeatNumber(), ticket.getStatus(), ticket.getIssuedAt());
        }).toList();
    }

    private Booking owned(String username, Long id) {
        Booking booking = bookings.findById(id).orElseThrow(() -> BusinessException.notFound("BOOKING_NOT_FOUND"));
        if (!booking.getMember().getUser().getUsername().equals(username)) {
            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }
        return booking;
    }

    private BookingResponse response(Booking booking) {
        List<BookingResponse.SeatItem> items = bookingSeats.findByBookingIdOrderByIdAsc(booking.getId()).stream()
                .map(item -> new BookingResponse.SeatItem(item.getSeat().getId(),
                        item.getSeat().getRowLabel() + item.getSeat().getSeatNumber(),
                        item.getSeat().getSeatType(), item.getUnitPrice(), item.getStatus()))
                .toList();
        Showtime showtime = booking.getShowtime();
        String latestPaymentStatus = payments.findByBookingIdOrderByCreatedAtDescIdDesc(booking.getId()).stream()
                .findFirst().map(payment -> payment.getStatus()).orElse(null);
        var comboItems = bookingCombos.findByBookingIdOrderByIdAsc(booking.getId()).stream()
                .map(line -> new BookingResponse.ComboItem(line.getCombo().getId(), line.getNameSnapshot(),
                        line.getQuantity(), line.getUnitPrice())).toList();
        Long promotionId = bookingPromotions.findByBookingId(booking.getId())
                .map(applied -> applied.getPromotion().getId()).orElse(null);
        return new BookingResponse(booking.getId(), booking.getBookingCode(), booking.getStatus(), showtime.getId(),
                showtime.getMovie().getTitle(), showtime.getMovie().getPosterUrl(), showtime.getRoom().getName(),
                showtime.getStartsAt(), booking.getExpiresAt(), booking.getSubtotal(), booking.getDiscountAmount(),
                booking.getComboSubtotal(), booking.getPointsUsed(), booking.getPointsDiscountAmount(),
                booking.getTotalAmount(), promotionId, comboItems, latestPaymentStatus,
                payments.existsByBookingIdAndStatus(booking.getId(), "RECONCILIATION_REQUIRED"), items);
    }

    private void expireHolds(Long showtimeId, Instant now) {
        for (Booking expired : bookings.findExpiredHolds(showtimeId, now)) {
            expired.setStatus("EXPIRED");
            for (BookingSeat item : bookingSeats.findByBookingIdOrderByIdAsc(expired.getId())) {
                if ("HELD".equals(item.getStatus())) {
                    item.setStatus("EXPIRED");
                }
            }
        }
        bookingSeats.flush();
    }
}

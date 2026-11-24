package com.cinema.service;

import com.cinema.entity.Booking;
import com.cinema.entity.BookingSeat;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.BookingSeatRepository;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingExpiryService {
    private final BookingRepository bookings;
    private final BookingSeatRepository bookingSeats;

    public BookingExpiryService(BookingRepository bookings, BookingSeatRepository bookingSeats) {
        this.bookings = bookings;
        this.bookingSeats = bookingSeats;
    }

    @Scheduled(fixedDelayString = "${booking.expiration-sweep-ms:60000}")
    @Transactional
    public void expireHolds() {
        Instant now = Instant.now();
        for (Booking booking : bookings.findTop100ByStatusAndExpiresAtBeforeOrderByIdAsc("PENDING_PAYMENT", now)) {
            booking.setStatus("EXPIRED");
            for (BookingSeat item : bookingSeats.findByBookingIdOrderByIdAsc(booking.getId())) {
                if ("HELD".equals(item.getStatus())) {
                    item.setStatus("EXPIRED");
                }
            }
        }
    }
}

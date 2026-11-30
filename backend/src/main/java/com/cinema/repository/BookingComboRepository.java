package com.cinema.repository;

import com.cinema.entity.BookingCombo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingComboRepository extends JpaRepository<BookingCombo, Long> {
    List<BookingCombo> findByBookingIdOrderByIdAsc(Long bookingId);
    void deleteByBookingId(Long bookingId);
}

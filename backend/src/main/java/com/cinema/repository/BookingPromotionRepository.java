package com.cinema.repository;

import com.cinema.entity.BookingPromotion;
import com.cinema.entity.BookingPromotionId;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingPromotionRepository extends JpaRepository<BookingPromotion, BookingPromotionId> {
    Optional<BookingPromotion> findByBookingId(Long bookingId);
    void deleteByBookingId(Long bookingId);
}

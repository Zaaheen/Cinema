package com.cinema.repository;

import com.cinema.entity.BookingCancellation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingCancellationRepository extends JpaRepository<BookingCancellation, Long> {
    List<BookingCancellation> findByRefundStatusOrderByCancelledAtAsc(String status);
}

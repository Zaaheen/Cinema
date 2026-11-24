package com.cinema.repository;

import com.cinema.entity.Ticket;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    List<Ticket> findByBookingSeatBookingIdOrderByIdAsc(Long bookingId);
}

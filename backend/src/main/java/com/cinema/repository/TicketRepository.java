
package com.cinema.repository;

import com.cinema.entity.Ticket;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    List<Ticket> findByBookingSeatBookingIdOrderByIdAsc(Long bookingId);

    Optional<Ticket> findByTicketCode(String ticketCode);
}

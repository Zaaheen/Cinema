package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.cinema.dto.catalog.SeatMapResponse;
import com.cinema.entity.Movie;
import com.cinema.entity.Room;
import com.cinema.entity.Seat;
import com.cinema.entity.Showtime;
import com.cinema.repository.SeatPriceRepository;
import com.cinema.service.CatalogService;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
class SeatMapMissingPriceTransactionTests {
    @Autowired private CatalogService catalogService;
    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transactions;
    @MockitoBean private SeatPriceRepository seatPrices;

    @Test
    void missingPriceDoesNotTurnReadOnlySeatMapIntoServerError() {
        when(seatPrices.findActiveExact(any(), any(), any())).thenReturn(List.of());
        when(seatPrices.findActiveGeneric(any(), any())).thenReturn(List.of());
        Long showtimeId = transactions.execute(ignored -> {
            Movie movie = new Movie();
            movie.setTitle("Unpriced seat map test");
            movie.setVersion("UNPRICED");
            movie.setDurationMinutes(120);
            movie.setStatus("NOW_SHOWING");
            entityManager.persist(movie);

            Room room = new Room();
            room.setName("Unpriced seat map room " + System.nanoTime());
            room.setStatus("ACTIVE");
            entityManager.persist(room);

            Showtime showtime = new Showtime();
            showtime.setMovie(movie);
            showtime.setRoom(room);
            showtime.setStartsAt(Instant.now().plus(Duration.ofHours(2)));
            showtime.setEndsAt(showtime.getStartsAt().plus(Duration.ofHours(2)));
            showtime.setStatus("SCHEDULED");
            entityManager.persist(showtime);

            Seat seat = new Seat();
            seat.setRoom(room);
            seat.setRowLabel("A");
            seat.setSeatNumber(1);
            seat.setSeatType("STANDARD");
            seat.setStatus("AVAILABLE");
            entityManager.persist(seat);
            entityManager.flush();
            return showtime.getId();
        });

        SeatMapResponse map = catalogService.seatMap(showtimeId, null);
        assertTrue(map.salesOpen());
        assertEquals(1, map.seats().size());
        assertEquals("AVAILABLE", map.seats().getFirst().availability());
        assertNull(map.seats().getFirst().unitPrice());
    }
}

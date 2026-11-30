package com.cinema.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cinema.dto.price.ResolvedSeatPrice;
import com.cinema.entity.Movie;
import com.cinema.entity.Room;
import com.cinema.entity.Seat;
import com.cinema.entity.Showtime;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BannerRepository;
import com.cinema.repository.BookingSeatRepository;
import com.cinema.repository.MovieRepository;
import com.cinema.repository.PromotionRepository;
import com.cinema.repository.SeatPriceRepository;
import com.cinema.repository.SeatRepository;
import com.cinema.repository.ShowtimeRepository;
import com.cinema.service.PricingService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CatalogSeatMapPricingTests {
    @Test
    void largeSeatMapResolvesEachSeatTypeOnceIncludingMissingPrices() {
        Room room = new Room();
        room.setId(7L);
        room.setName("IMAX test room");
        room.setStatus("ACTIVE");
        Movie movie = new Movie();
        movie.setTitle("Test movie");
        movie.setStatus("NOW_SHOWING");
        Showtime showtime = new Showtime();
        showtime.setId(9L);
        showtime.setRoom(room);
        showtime.setMovie(movie);
        showtime.setStartsAt(Instant.now().plus(Duration.ofHours(2)));
        showtime.setEndsAt(showtime.getStartsAt().plus(Duration.ofHours(2)));
        showtime.setStatus("SCHEDULED");

        List<Seat> roomSeats = IntStream.range(0, 96).mapToObj(index -> {
            Seat seat = new Seat();
            seat.setId((long) index + 1);
            seat.setRoom(room);
            seat.setRowLabel(String.valueOf((char) ('A' + index / 12)));
            seat.setSeatNumber(index % 12 + 1);
            seat.setSeatType(index < 72 ? "STANDARD" : "VIP");
            seat.setStatus("AVAILABLE");
            return seat;
        }).toList();

        ShowtimeRepository showtimes = mock(ShowtimeRepository.class);
        SeatRepository seats = mock(SeatRepository.class);
        BookingSeatRepository bookingSeats = mock(BookingSeatRepository.class);
        PricingService pricing = mock(PricingService.class);
        when(showtimes.findById(9L)).thenReturn(Optional.of(showtime));
        when(seats.findByRoomIdOrderByRowLabelAscSeatNumberAsc(7L)).thenReturn(roomSeats);
        when(bookingSeats.findActiveForSeatMap(eq(9L), any(Instant.class))).thenReturn(List.of());
        when(pricing.resolveSeatPrice(eq(showtime), any(Seat.class))).thenAnswer(invocation -> {
            Seat seat = invocation.getArgument(1);
            if ("VIP".equals(seat.getSeatType())) {
                throw BusinessException.conflict("PRICE_NOT_CONFIGURED");
            }
            return new ResolvedSeatPrice(new BigDecimal("100000"), 1L, 1L, LocalDate.now());
        });

        CatalogServiceImpl catalog = new CatalogServiceImpl(mock(MovieRepository.class),
                mock(BannerRepository.class), mock(PromotionRepository.class), mock(SeatPriceRepository.class),
                showtimes, seats, bookingSeats, pricing);
        var result = catalog.seatMap(9L, null);

        assertTrue(result.salesOpen());
        assertEquals(96, result.seats().size());
        assertEquals(72, result.seats().stream().filter(seat -> seat.unitPrice() != null).count());
        assertEquals(new BigDecimal("100000"), result.seats().getFirst().unitPrice());
        assertNull(result.seats().getLast().unitPrice());
        verify(pricing).resolveSeatPrice(eq(showtime),
                org.mockito.ArgumentMatchers.argThat(seat -> "STANDARD".equals(seat.getSeatType())));
        verify(pricing).resolveSeatPrice(eq(showtime),
                org.mockito.ArgumentMatchers.argThat(seat -> "VIP".equals(seat.getSeatType())));
    }
}

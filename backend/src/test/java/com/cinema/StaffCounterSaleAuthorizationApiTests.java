package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cinema.entity.Movie;
import com.cinema.entity.Role;
import com.cinema.entity.Room;
import com.cinema.entity.Seat;
import com.cinema.entity.SeatPrice;
import com.cinema.entity.Showtime;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.MovieRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.RoleRepository;
import com.cinema.repository.RoomRepository;
import com.cinema.repository.SeatPriceRepository;
import com.cinema.repository.SeatRepository;
import com.cinema.repository.ShowtimeRepository;
import com.cinema.repository.TicketRepository;
import com.cinema.repository.UserRepository;
import com.cinema.security.JwtService;
import com.cinema.service.SeatPriceCanonicalizer;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * HTTP authorization for counter sales under the decisions approved on
 * 10/12/2026: ADMIN may view, checkout and confirm any counter booking,
 * while EMPLOYEE is limited to bookings they created; only the creator may
 * create a counter VNPAY payment (ADMIN included). Counter/report success
 * responses are raw DTOs (no ApiResponse envelope), and sales reports only
 * ever contain the caller's own rows. This H2 profile test only proves the
 * HTTP/service behaviour; PostgreSQL migration and concurrent-confirmation
 * evidence remains in {@code StaffCounterSalePostgresTests} (Testcontainers).
 */
@SpringBootTest(properties = {
        "vnpay.enabled=true",
        "vnpay.tmn-code=TEST1234",
        "vnpay.hash-secret=vnpay-unit-test-secret-not-a-real-credential"
})
@ActiveProfiles("test")
@Transactional
class StaffCounterSaleAuthorizationApiTests {

    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private RoleRepository roles;
    @Autowired private UserRepository users;
    @Autowired private MovieRepository movies;
    @Autowired private RoomRepository rooms;
    @Autowired private SeatRepository seats;
    @Autowired private ShowtimeRepository showtimes;
    @Autowired private SeatPriceRepository prices;
    @Autowired private BookingRepository bookings;
    @Autowired private PaymentRepository payments;
    @Autowired private TicketRepository tickets;
    @Autowired private JwtService jwtService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();
    }

    @Test
    void adminCanViewAndConfirmOtherEmployeesCounterSaleWhileEmployeeIsLimitedToOwn() throws Exception {
        User employeeA = user("EMPLOYEE");
        User employeeB = user("EMPLOYEE");
        User admin = user("ADMIN");
        User member = user("MEMBER");

        Fixture first = fixture();
        String holdBody = """
                {"showtimeId":%d,"seatIds":[%d],"customerContact":null}
                """.formatted(first.showtimeId(), first.seatId());

        mvc.perform(post("/api/v1/staff/ticket-sales/holds")
                        .contentType(MediaType.APPLICATION_JSON).content(holdBody))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/staff/ticket-sales/holds")
                        .header("Authorization", bearer(member))
                        .contentType(MediaType.APPLICATION_JSON).content(holdBody))
                .andExpect(status().isForbidden());

        long firstBookingId = bookingId(mvc.perform(post("/api/v1/staff/ticket-sales/holds")
                        .header("Authorization", bearer(employeeA))
                        .contentType(MediaType.APPLICATION_JSON).content(holdBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.channel").value("COUNTER"))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andReturn().getResponse().getContentAsString());

        // EMPLOYEE ownership: another employee cannot view (404) or confirm (403).
        mvc.perform(get("/api/v1/staff/ticket-sales/{id}", firstBookingId)
                        .header("Authorization", bearer(employeeB)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/confirm", firstBookingId)
                        .header("Authorization", bearer(employeeB)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("NOT_BOOKING_CREATOR"));
        assertEquals(0, payments.findByBookingIdOrderByCreatedAtDescIdDesc(firstBookingId).size());
        assertEquals(0, tickets.findByBookingSeatBookingIdOrderByIdAsc(firstBookingId).size());

        // APPROVED: ADMIN can view any counter booking.
        mvc.perform(get("/api/v1/staff/ticket-sales/{id}", firstBookingId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstBookingId));

        // APPROVED: only the creator or ADMIN may checkout; another employee
        // gets 404. The booking is still PENDING_PAYMENT with a valid hold
        // and no payment attempt, so the ADMIN checkout must succeed.
        String checkoutBody = "{\"combos\":[],\"promotionId\":null,\"pointsUsed\":0}";
        mvc.perform(put("/api/v1/staff/ticket-sales/{id}/checkout", firstBookingId)
                        .header("Authorization", bearer(employeeB))
                        .contentType(MediaType.APPLICATION_JSON).content(checkoutBody))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/staff/ticket-sales/{id}/checkout", firstBookingId)
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(checkoutBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        // Creator confirms with CASH; a sequential retry stays idempotent.
        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/confirm", firstBookingId)
                        .header("Authorization", bearer(employeeA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.latestPaymentMethod").value("CASH"));
        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/confirm", firstBookingId)
                        .header("Authorization", bearer(employeeA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
        assertEquals(1, payments.findByBookingIdOrderByCreatedAtDescIdDesc(firstBookingId).size());
        assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(firstBookingId).size());

        // APPROVED: ADMIN can confirm a counter booking created by an employee.
        Fixture second = fixture();
        long secondBookingId = bookingId(mvc.perform(post("/api/v1/staff/ticket-sales/holds")
                        .header("Authorization", bearer(employeeA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"showtimeId":%d,"seatIds":[%d],"customerContact":null}
                                """.formatted(second.showtimeId(), second.seatId())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/confirm", secondBookingId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.latestPaymentMethod").value("CASH"));
        assertEquals(admin.getUsername(),
                bookings.findById(secondBookingId).orElseThrow().getConfirmedByUser().getUsername());
        assertEquals(1, payments.findByBookingIdOrderByCreatedAtDescIdDesc(secondBookingId).size());
        assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(secondBookingId).size());

        // APPROVED: sales reports only ever contain the caller's own rows,
        // including for ADMIN. employeeA created both bookings and confirmed
        // the first with CASH; ADMIN created none and confirmed the second.
        String from = Instant.now().minusSeconds(3600).toString();
        String to = Instant.now().plusSeconds(3600).toString();

        mvc.perform(get("/api/v1/staff/sales-reports/summary")
                        .header("Authorization", bearer(employeeA))
                        .param("fromDate", from).param("toDate", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.totalCreatedBookings").value(2))
                .andExpect(jsonPath("$.totalConfirmedCashBookings").value(1));
        mvc.perform(get("/api/v1/staff/sales-reports/summary")
                        .header("Authorization", bearer(admin))
                        .param("fromDate", from).param("toDate", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCreatedBookings").value(0))
                .andExpect(jsonPath("$.totalConfirmedCashBookings").value(1));
        mvc.perform(get("/api/v1/staff/sales-reports/summary")
                        .header("Authorization", bearer(employeeB))
                        .param("fromDate", from).param("toDate", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCreatedBookings").value(0))
                .andExpect(jsonPath("$.totalConfirmedCashBookings").value(0));
        mvc.perform(get("/api/v1/staff/sales-reports/history")
                        .header("Authorization", bearer(admin))
                        .param("fromDate", from).param("toDate", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookingId").value(secondBookingId));
    }

    @Test
    void onlyCreatorCanCreateCounterVnpayEvenAdminCannot() throws Exception {
        User employeeA = user("EMPLOYEE");
        User employeeB = user("EMPLOYEE");
        User admin = user("ADMIN");
        Fixture fixture = fixture();

        long bookingId = bookingId(mvc.perform(post("/api/v1/staff/ticket-sales/holds")
                        .header("Authorization", bearer(employeeA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"showtimeId":%d,"seatIds":[%d],"customerContact":null}
                                """.formatted(fixture.showtimeId(), fixture.seatId())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        // APPROVED: only the creator creates the counter VNPAY payment;
        // another employee and even ADMIN receive the current 404 contract.
        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/vnpay/create", bookingId)
                        .header("Authorization", bearer(employeeB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("BOOKING_NOT_FOUND"));
        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/vnpay/create", bookingId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("BOOKING_NOT_FOUND"));

        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/vnpay/create", bookingId)
                        .header("Authorization", bearer(employeeA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.bookingId").value(bookingId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.paymentId").isNumber());
    }

    private long bookingId(String response) {
        return Long.parseLong(response.replaceFirst("(?s).*\"id\":(\\d+).*", "$1"));
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateAccessToken(user);
    }

    private User user(String roleCode) {
        Role role = roles.findByCode(roleCode).orElseGet(() -> {
            Role value = new Role();
            value.setCode(roleCode);
            value.setName(roleCode);
            return roles.saveAndFlush(value);
        });
        User user = new User();
        user.setUsername("cauth-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        user.setPasswordHash("hash");
        user.setFullName("Counter " + roleCode);
        user.setStatus(UserStatus.ACTIVE);
        user.setRole(role);
        return users.saveAndFlush(user);
    }

    private Fixture fixture() {
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Movie movie = new Movie();
        movie.setTitle("Counter auth " + key);
        movie.setVersion("2D-" + key);
        movie.setDurationMinutes(120);
        movie.setStatus("NOW_SHOWING");
        movie = movies.saveAndFlush(movie);

        Room room = new Room();
        room.setName("CA-" + key);
        room.setStatus("ACTIVE");
        room = rooms.saveAndFlush(room);

        Seat seat = new Seat();
        seat.setRoom(room);
        seat.setRowLabel("A");
        seat.setSeatNumber(1);
        seat.setSeatType("STANDARD");
        seat.setStatus("AVAILABLE");
        seat = seats.saveAndFlush(seat);

        Showtime showtime = new Showtime();
        showtime.setMovie(movie);
        showtime.setRoom(room);
        showtime.setStartsAt(Instant.now().plusSeconds(10800));
        showtime.setEndsAt(Instant.now().plusSeconds(18000));
        showtime.setStatus("SCHEDULED");
        showtime = showtimes.saveAndFlush(showtime);

        SeatPrice price = new SeatPrice();
        price.setSeatType("STANDARD");
        price.setMovieVersion(movie.getVersion());
        price.setMovieVersionKey(SeatPriceCanonicalizer.key(movie.getVersion()));
        price.setPrice(new BigDecimal("100000"));
        price.setValidFrom(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
        price.setStatus("ACTIVE");
        price.setOrigin("ADMIN_APPROVED");
        prices.saveAndFlush(price);

        return new Fixture(showtime.getId(), seat.getId());
    }

    private record Fixture(Long showtimeId, Long seatId) {
    }
}

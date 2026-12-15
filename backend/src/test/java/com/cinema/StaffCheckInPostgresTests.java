package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cinema.dto.booking.BookingResponse;
import com.cinema.dto.booking.CreateBookingRequest;
import com.cinema.dto.staff.CheckInResponse;
import com.cinema.entity.Member;
import com.cinema.entity.Movie;
import com.cinema.entity.Payment;
import com.cinema.entity.Role;
import com.cinema.entity.Room;
import com.cinema.entity.Seat;
import com.cinema.entity.SeatPrice;
import com.cinema.entity.Showtime;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.MemberRepository;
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
import com.cinema.service.BookingService;
import com.cinema.service.SeatPriceCanonicalizer;
import com.cinema.service.VnpayAmount;
import com.cinema.service.VnpayCallbackService;
import com.cinema.service.VnpayPaymentService;
import com.cinema.service.VnpaySignatureService;
import com.cinema.service.staff.StaffCheckInService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Kiểm thử check-in tại quầy trên PostgreSQL thật.
 *
 * <p>Cửa sổ check-in được cấu hình 2 giờ trước giờ chiếu và 30 phút sau giờ
 * chiếu để kiểm tra enforcement phía server.</p>
 */
@SpringBootTest(properties = {
        "spring.profiles.active=local",
        "app.check-in.open-before=PT2H",
        "app.check-in.close-after-start=PT30M"
})
@Testcontainers(disabledWithoutDocker = true)
class StaffCheckInPostgresTests {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cinema_staff_check_in_test")
            .withUsername("cinema")
            .withPassword("cinema");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.jwt.secret", () -> "staff-check-in-test-jwt-secret-0123456789abcdef");
        registry.add("vnpay.enabled", () -> true);
        registry.add("vnpay.tmn-code", () -> "TEST1234");
        registry.add("vnpay.hash-secret", () -> "vnpay-unit-test-secret-not-a-real-credential");
    }

    @Autowired private StaffCheckInService checkInService;
    @Autowired private BookingService bookingService;
    @Autowired private VnpayPaymentService paymentService;
    @Autowired private VnpayCallbackService callbackService;
    @Autowired private VnpaySignatureService signature;
    @Autowired private BookingRepository bookings;
    @Autowired private PaymentRepository payments;
    @Autowired private TicketRepository tickets;
    @Autowired private MovieRepository movies;
    @Autowired private RoomRepository rooms;
    @Autowired private SeatRepository seats;
    @Autowired private ShowtimeRepository showtimes;
    @Autowired private SeatPriceRepository prices;
    @Autowired private RoleRepository roles;
    @Autowired private UserRepository users;
    @Autowired private MemberRepository members;
    @Autowired private JwtService jwt;
    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy filter;

    @Test
    void checkInReturnsTenDistinctTicketsAndDoesNotChangeTicketState() {
        Instant startsAt = Instant.now().plus(Duration.ofMinutes(90));
        PaidBooking booking = paidOnlineBooking(startsAt, 10);
        User employee = employee();

        CheckInResponse lookup = checkInService.lookup(employee.getUsername(), booking.bookingCode());

        assertEquals(booking.bookingId(), lookup.bookingId());
        assertEquals("PAID", lookup.bookingStatus());
        assertEquals("ONLINE", lookup.channel());
        assertEquals(10, lookup.ticketCount());
        assertTrue(lookup.checkInOpen());
        assertEquals(10, lookup.tickets().stream()
                .filter(ticket -> "ISSUED".equals(ticket.status()))
                .count());
        assertEquals(10, lookup.tickets().stream()
                .map(CheckInResponse.TicketItem::ticketCode)
                .distinct()
                .count());

        CheckInResponse confirmed = checkInService.confirm(
                employee.getUsername(), booking.bookingCode().toLowerCase());

        assertEquals(10, confirmed.ticketCount());
        assertTrue(confirmed.tickets().stream()
                .allMatch(ticket -> "ISSUED".equals(ticket.status())));

        // Idempotent: gọi lại không tạo vé mới và không đổi trạng thái vé.
        CheckInResponse repeated = checkInService.confirm(
                employee.getUsername(), booking.bookingCode());
        assertEquals(10, repeated.ticketCount());
        assertEquals(10, tickets.findByBookingSeatBookingIdOrderByIdAsc(
                booking.bookingId()).size());
        assertEquals("PAID", bookings.findById(booking.bookingId())
                .orElseThrow().getStatus());
    }

    @Test
    void checkInWindowIsEnforcedBeforeShowtime() {
        Instant startsAt = Instant.now().plus(Duration.ofHours(4));
        PaidBooking booking = paidOnlineBooking(startsAt, 1);
        User employee = employee();

        CheckInResponse lookup = checkInService.lookup(employee.getUsername(), booking.bookingCode());
        assertFalse(lookup.checkInOpen());
        assertNotNull(lookup.window().opensAt());
        assertNotNull(lookup.window().closesAt());

        BusinessException error = assertThrows(BusinessException.class,
                () -> checkInService.confirm(employee.getUsername(), booking.bookingCode()));
        assertEquals(409, error.getStatus().value());
        assertEquals("CHECK_IN_NOT_OPEN", error.getMessage());
    }

    @Test
    void unpaidBookingCannotCheckInAndCreatesNoTicket() {
        Fixture fixture = fixture(Instant.now().plus(Duration.ofMinutes(90)), 2);
        Member member = member();

        BookingResponse held = bookingService.create(member.getUser().getUsername(),
                new CreateBookingRequest(fixture.showtimeId(), fixture.seatIds()));

        BusinessException error = assertThrows(BusinessException.class,
                () -> checkInService.confirm(employee().getUsername(), held.bookingCode()));
        assertEquals(409, error.getStatus().value());
        assertEquals("BOOKING_NOT_PAID", error.getMessage());
        assertTrue(tickets.findByBookingSeatBookingIdOrderByIdAsc(held.id()).isEmpty());
    }

    @Test
    void invalidAndUnknownCodesReturnBadRequestAndNotFound() {
        User employee = employee();

        BusinessException malformed = assertThrows(BusinessException.class,
                () -> checkInService.lookup(employee.getUsername(), "not-a-booking-code"));
        assertEquals(400, malformed.getStatus().value());
        assertEquals("INVALID_BOOKING_CODE", malformed.getMessage());

        String unknown = "CB" + "f".repeat(18);
        BusinessException missing = assertThrows(BusinessException.class,
                () -> checkInService.lookup(employee.getUsername(), unknown));
        assertEquals(404, missing.getStatus().value());
        assertEquals("BOOKING_NOT_FOUND", missing.getMessage());

        BusinessException ghost = assertThrows(BusinessException.class,
                () -> checkInService.lookup("ghost-employee", unknown));
        assertEquals(403, ghost.getStatus().value());
        assertEquals("EMPLOYEE_NOT_FOUND", ghost.getMessage());
    }

    @Test
    void checkInRoutesRequireEmployeeRoleAndReturnRawDto() throws Exception {
        PaidBooking booking = paidOnlineBooking(
                Instant.now().plus(Duration.ofMinutes(90)), 1);
        User employee = employee();
        Member member = member();
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();

        mvc.perform(get("/api/v1/staff/check-in/{bookingCode}", booking.bookingCode()))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/staff/check-in/{bookingCode}", booking.bookingCode())
                        .header("Authorization", bearer(member.getUser())))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/staff/check-in/{bookingCode}", booking.bookingCode())
                        .header("Authorization", bearer(employee)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingCode").value(booking.bookingCode()))
                .andExpect(jsonPath("$.ticketCount").value(1));

        mvc.perform(post("/api/v1/staff/check-in/{bookingCode}/confirm", booking.bookingCode())
                        .header("Authorization", bearer(employee)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingCode").value(booking.bookingCode()))
                .andExpect(jsonPath("$.tickets[0].ticketCode").isString());
    }

    private PaidBooking paidOnlineBooking(Instant startsAt, int seatCount) {
        Fixture fixture = fixture(startsAt, seatCount);
        Member member = member();
        String username = member.getUser().getUsername();

        BookingResponse booking = bookingService.create(username,
                new CreateBookingRequest(fixture.showtimeId(), fixture.seatIds()));
        var attempt = paymentService.create(username, booking.id(), "127.0.0.1");
        Payment payment = payments.findById(attempt.paymentId()).orElseThrow();

        Map<String, String> callback = callback(
                payment.getProviderReference(),
                VnpayAmount.encode(booking.totalAmount()),
                uniqueTransactionNo());

        assertEquals("00", callbackService.ipn(callback).RspCode());
        assertEquals("PAID", bookings.findById(booking.id()).orElseThrow().getStatus());
        assertEquals(seatCount, tickets.findByBookingSeatBookingIdOrderByIdAsc(
                booking.id()).size());

        return new PaidBooking(booking.id(), booking.bookingCode());
    }

    private String uniqueTransactionNo() {
        return String.format("%015d", System.nanoTime() % 1_000_000_000_000_000L);
    }

    private Map<String, String> callback(String reference, String amount, String transactionNo) {
        Map<String, String> values = new HashMap<>();
        values.put("vnp_TmnCode", "TEST1234");
        values.put("vnp_TxnRef", reference);
        values.put("vnp_Amount", amount);
        values.put("vnp_ResponseCode", "00");
        values.put("vnp_TransactionStatus", "00");
        values.put("vnp_TransactionNo", transactionNo);
        values.put("vnp_SecureHash", signature.sign(values));
        return values;
    }

    private String bearer(User user) {
        return "Bearer " + jwt.generateAccessToken(user);
    }

    private Fixture fixture(Instant startsAt, int seatCount) {
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Movie movie = new Movie();
        movie.setTitle("Check-in " + key);
        movie.setVersion("2D-" + key);
        movie.setDurationMinutes(120);
        movie.setStatus("NOW_SHOWING");
        movie = movies.saveAndFlush(movie);

        Room room = new Room();
        room.setName("CI-" + key);
        room.setStatus("ACTIVE");
        room = rooms.saveAndFlush(room);

        List<Long> seatIds = new ArrayList<>();
        for (int number = 1; number <= seatCount; number++) {
            Seat seat = new Seat();
            seat.setRoom(room);
            seat.setRowLabel("A");
            seat.setSeatNumber(number);
            seat.setSeatType("STANDARD");
            seat.setStatus("AVAILABLE");
            seatIds.add(seats.saveAndFlush(seat).getId());
        }

        Showtime showtime = new Showtime();
        showtime.setMovie(movie);
        showtime.setRoom(room);
        showtime.setStartsAt(startsAt);
        showtime.setEndsAt(startsAt.plus(Duration.ofHours(2)));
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

        return new Fixture(showtime.getId(), seatIds);
    }

    private User employee() {
        Role role = roles.findByCode("EMPLOYEE").orElseThrow();
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = new User();
        user.setUsername("emp" + key);
        user.setPasswordHash("test-hash");
        user.setFullName("Check-in Employee");
        user.setStatus(UserStatus.ACTIVE);
        user.setRole(role);
        return users.saveAndFlush(user);
    }

    private Member member() {
        Role role = roles.findByCode("MEMBER").orElseThrow();
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = new User();
        user.setUsername("ctm" + key);
        user.setPasswordHash("test-hash");
        user.setFullName("Check-in Member");
        user.setPhone("09" + key.substring(0, 8));
        user.setStatus(UserStatus.ACTIVE);
        user.setRole(role);
        user = users.saveAndFlush(user);

        Member member = new Member();
        member.setUser(user);
        member.setMemberCode("CI" + key);
        return members.saveAndFlush(member);
    }

    private record Fixture(Long showtimeId, List<Long> seatIds) {
    }

    private record PaidBooking(Long bookingId, String bookingCode) {
    }
}

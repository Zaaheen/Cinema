package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cinema.dto.booking.CreateBookingRequest;
import com.cinema.entity.Booking;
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
import com.cinema.repository.BookingSeatRepository;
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
import com.cinema.service.BookingService;
import com.cinema.service.BookingExpiryService;
import com.cinema.service.VnpayCallbackService;
import com.cinema.service.VnpayPaymentService;
import com.cinema.service.VnpaySignatureService;
import com.cinema.service.SeatPriceCanonicalizer;
import com.cinema.security.JwtService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = "spring.profiles.active=local")
@Testcontainers(disabledWithoutDocker = true)
class VnpayPostgresLifecycleTests {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cinema_vnpay_test").withUsername("cinema").withPassword("cinema");

    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.jwt.secret", () -> "vnpay-test-jwt-secret-only-0123456789abcdef");
        registry.add("vnpay.enabled", () -> true);
        registry.add("vnpay.tmn-code", () -> "TEST1234");
        registry.add("vnpay.hash-secret", () -> "vnpay-unit-test-secret-not-a-real-credential");
    }

    @Autowired private BookingService bookingService;
    @Autowired private BookingExpiryService bookingExpiry;
    @Autowired private VnpayPaymentService paymentService;
    @Autowired private VnpayCallbackService callbackService;
    @Autowired private VnpaySignatureService signature;
    @Autowired private BookingRepository bookings;
    @Autowired private BookingSeatRepository bookingSeats;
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
    void seatMapExposesBackendPriceWithoutChangingSeatAvailability() throws Exception {
        Fixture fixture = fixture();
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();
        mvc.perform(get("/api/v1/showtimes/{id}/seat-map", fixture.showtimeId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.seats[0].availability").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.seats[0].unitPrice").value(100000));
    }

    @Test
    void twoMembersCompetingForSeatProduceOneHoldAndOneConflict() throws Exception {
        Fixture fixture = fixture();
        String first = member().getUser().getUsername();
        String second = member().getUser().getUsername();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> one = pool.submit(() -> createResult(first, fixture, ready, start));
            Future<String> two = pool.submit(() -> createResult(second, fixture, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<String> results = List.of(one.get(30, TimeUnit.SECONDS), two.get(30, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter("CREATED"::equals).count());
            assertEquals(1, results.stream().filter("CONFLICT"::equals).count());
        } finally { start.countDown(); pool.shutdownNow(); }
    }

    @Test
    void paymentReturnDoesNotFulfillAndDuplicateIpnIssuesOneTicket() throws Exception {
        Fixture fixture = fixture();
        String username = member().getUser().getUsername();
        Long bookingId = bookingService.create(username,
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId()))).id();
        var attempt = paymentService.create(username, bookingId, "127.0.0.1");
        assertEquals(attempt.paymentId(), paymentService.create(username, bookingId, "127.0.0.1").paymentId());
        assertThrows(BusinessException.class, () -> paymentService.create("somebody-else", bookingId, "127.0.0.1"));
        var payment = payments.findById(attempt.paymentId()).orElseThrow();
        Map<String, String> callback = callback(payment.getProviderReference(), "10000000", "123456789");
        assertEquals("04", callbackService.ipn(callback(payment.getProviderReference(), "999900", "123456789")).RspCode());
        assertEquals("PENDING", payments.findById(attempt.paymentId()).orElseThrow().getStatus());
        assertEquals(attempt.paymentId().toString(), callbackService.validatedReturnPaymentId(callback));
        assertEquals("PENDING_PAYMENT", bookings.findById(bookingId).orElseThrow().getStatus());
        assertEquals("00", callbackService.ipn(callback).RspCode());
        assertEquals("02", callbackService.ipn(callback).RspCode());
        assertEquals("PAID", bookings.findById(bookingId).orElseThrow().getStatus());
        assertEquals("SUCCESS", payments.findById(attempt.paymentId()).orElseThrow().getStatus());
        assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(bookingId).size());
        assertEquals("CONFIRMED", bookingSeats.findByBookingIdOrderByIdAsc(bookingId).getFirst().getStatus());
        assertThrows(BusinessException.class, () -> paymentService.create(username, bookingId, "127.0.0.1"));
    }

    @Test
    void secondPaidAttemptAfterRetryIsKeptForReconciliation() {
        Fixture fixture = fixture();
        String username = member().getUser().getUsername();
        Long bookingId = bookingService.create(username,
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId()))).id();
        Long firstId = paymentService.create(username, bookingId, "127.0.0.1").paymentId();
        String firstRef = payments.findById(firstId).orElseThrow().getProviderReference();
        assertEquals("00", callbackService.ipn(callback(firstRef, "10000000", "345678901", "24", "02")).RspCode());
        Long secondId = paymentService.create(username, bookingId, "127.0.0.1").paymentId();
        assertNotEquals(firstId, secondId);
        String secondRef = payments.findById(secondId).orElseThrow().getProviderReference();
        assertEquals("00", callbackService.ipn(callback(secondRef, "10000000", "456789012")).RspCode());
        assertEquals("00", callbackService.ipn(callback(firstRef, "10000000", "567890123")).RspCode());
        assertEquals("SUCCESS", payments.findById(secondId).orElseThrow().getStatus());
        assertEquals("RECONCILIATION_REQUIRED", payments.findById(firstId).orElseThrow().getStatus());
        assertEquals("PAID", bookings.findById(bookingId).orElseThrow().getStatus());
        assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(bookingId).size());
    }

    @Test
    void concurrentIpnCallbacksCommitOneTicket() throws Exception {
        Fixture fixture = fixture();
        String username = member().getUser().getUsername();
        Long bookingId = bookingService.create(username,
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId()))).id();
        var attempt = paymentService.create(username, bookingId, "127.0.0.1");
        String reference = payments.findById(attempt.paymentId()).orElseThrow().getProviderReference();
        Map<String, String> params = callback(reference, "10000000", "234567890");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() -> ipnResult(params, ready, start));
            Future<String> second = pool.submit(() -> ipnResult(params, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            List<String> results = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter("00"::equals).count());
            assertEquals(1, results.stream().filter("02"::equals).count());
            assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(bookingId).size());
        } finally { start.countDown(); pool.shutdownNow(); }
    }

    @Test
    void latePaidCallbackRecordsMoneyAndReleasesSeat() {
        Fixture fixture = fixture();
        String username = member().getUser().getUsername();
        Long bookingId = bookingService.create(username,
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId()))).id();
        var attempt = paymentService.create(username, bookingId, "127.0.0.1");
        Booking booking = bookings.findById(bookingId).orElseThrow();
        booking.setExpiresAt(Instant.now().minusSeconds(1));
        bookings.saveAndFlush(booking);
        var payment = payments.findById(attempt.paymentId()).orElseThrow();
        assertEquals("00", callbackService.ipn(callback(payment.getProviderReference(), "10000000", "987654321")).RspCode());
        assertEquals("SUCCESS", payments.findById(attempt.paymentId()).orElseThrow().getStatus());
        assertEquals("RECONCILIATION_REQUIRED", bookings.findById(bookingId).orElseThrow().getStatus());
        assertEquals("EXPIRED", bookingSeats.findByBookingIdOrderByIdAsc(bookingId).getFirst().getStatus());
        assertTrue(tickets.findByBookingSeatBookingIdOrderByIdAsc(bookingId).isEmpty());
    }

    @Test
    void expirationSweepReleasesSeatForAnotherMember() {
        Fixture fixture = fixture();
        String first = member().getUser().getUsername();
        String second = member().getUser().getUsername();
        Long firstBooking = bookingService.create(first,
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId()))).id();
        Booking expired = bookings.findById(firstBooking).orElseThrow();
        expired.setExpiresAt(Instant.now().minusSeconds(1)); bookings.saveAndFlush(expired);
        bookingExpiry.expireHolds();
        assertEquals("EXPIRED", bookings.findById(firstBooking).orElseThrow().getStatus());
        assertEquals("EXPIRED", bookingSeats.findByBookingIdOrderByIdAsc(firstBooking).getFirst().getStatus());
        Long secondBooking = bookingService.create(second,
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId()))).id();
        assertNotEquals(firstBooking, secondBooking);
    }

    @Test
    void paymentStatusIsPrivateAndIpnIsPublic() throws Exception {
        Fixture fixture = fixture();
        Member owner = member();
        Member stranger = member();
        Long bookingId = bookingService.create(owner.getUser().getUsername(),
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId()))).id();
        Long paymentId = paymentService.create(owner.getUser().getUsername(), bookingId, "127.0.0.1").paymentId();
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();
        mvc.perform(get("/api/v1/payments/{id}", paymentId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/payments/{id}", paymentId)
                .header("Authorization", "Bearer " + jwt.generateAccessToken(stranger.getUser())))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/bookings/{id}", bookingId)
                .header("Authorization", "Bearer " + jwt.generateAccessToken(stranger.getUser())))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/bookings/{id}/tickets", bookingId)
                .header("Authorization", "Bearer " + jwt.generateAccessToken(stranger.getUser())))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/payments/{id}", paymentId)
                .header("Authorization", "Bearer " + jwt.generateAccessToken(owner.getUser())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PENDING"));
        mvc.perform(get("/api/v1/payments/vnpay/ipn").param("vnp_TxnRef", "unknown"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.RspCode").value("97"));
        mvc.perform(get("/api/v1/payments/vnpay/ipn").param("vnp_TxnRef", "unknown", "duplicate"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.RspCode").value("97"));
    }

    @Test
    void databaseRejectsDuplicateMerchantReferenceAndSecondSuccessfulPayment() {
        Fixture fixture = fixture();
        String username = member().getUser().getUsername();
        Long bookingId = bookingService.create(username,
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId()))).id();
        Long firstId = paymentService.create(username, bookingId, "127.0.0.1").paymentId();
        Payment first = payments.findById(firstId).orElseThrow();
        Payment duplicate = paymentAttempt(first.getBooking(), first.getProviderReference(), "PENDING");
        assertThrows(DataIntegrityViolationException.class, () -> payments.saveAndFlush(duplicate));
        first.setStatus("SUCCESS"); payments.saveAndFlush(first);
        Payment secondSuccess = paymentAttempt(first.getBooking(), "CP" + UUID.randomUUID().toString().replace("-", ""), "SUCCESS");
        assertThrows(DataIntegrityViolationException.class, () -> payments.saveAndFlush(secondSuccess));
    }

    private String createResult(String username, Fixture fixture, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown(); assertTrue(start.await(10, TimeUnit.SECONDS));
        try {
            bookingService.create(username, new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId())));
            return "CREATED";
        } catch (BusinessException ex) {
            return ex.getStatus().value() == 409 ? "CONFLICT" : "UNEXPECTED:" + ex.getMessage();
        }
    }

    private String ipnResult(Map<String, String> params, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown(); assertTrue(start.await(10, TimeUnit.SECONDS));
        return callbackService.ipn(params).RspCode();
    }

    private Map<String, String> callback(String reference, String amount, String transactionNo) {
        return callback(reference, amount, transactionNo, "00", "00");
    }

    private Map<String, String> callback(String reference, String amount, String transactionNo,
            String responseCode, String transactionStatus) {
        Map<String, String> values = new HashMap<>();
        values.put("vnp_TmnCode", "TEST1234");
        values.put("vnp_TxnRef", reference);
        values.put("vnp_Amount", amount);
        values.put("vnp_ResponseCode", responseCode);
        values.put("vnp_TransactionStatus", transactionStatus);
        values.put("vnp_TransactionNo", transactionNo);
        values.put("vnp_SecureHash", signature.sign(values));
        return values;
    }

    private Payment paymentAttempt(Booking booking, String reference, String status) {
        Payment payment = new Payment(); payment.setBooking(booking); payment.setMethod("VNPAY");
        payment.setAmount(new BigDecimal("100000")); payment.setCurrency("VND");
        payment.setStatus(status); payment.setProviderReference(reference);
        payment.setExpiresAt(Instant.now().plusSeconds(300)); return payment;
    }

    private Fixture fixture() {
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Movie movie = new Movie(); movie.setTitle("VNPAY " + key); movie.setVersion("2D-" + key);
        movie.setDurationMinutes(120); movie.setStatus("NOW_SHOWING"); movie = movies.saveAndFlush(movie);
        Room room = new Room(); room.setName("VN-" + key); room.setStatus("ACTIVE"); room = rooms.saveAndFlush(room);
        Seat seat = new Seat(); seat.setRoom(room); seat.setRowLabel("A"); seat.setSeatNumber(1);
        seat.setSeatType("STANDARD"); seat.setStatus("AVAILABLE"); seat = seats.saveAndFlush(seat);
        Showtime showtime = new Showtime(); showtime.setMovie(movie); showtime.setRoom(room);
        showtime.setStartsAt(Instant.now().plusSeconds(7200)); showtime.setEndsAt(Instant.now().plusSeconds(14400));
        showtime.setStatus("SCHEDULED"); showtime = showtimes.saveAndFlush(showtime);
        SeatPrice price = new SeatPrice(); price.setSeatType("STANDARD"); price.setMovieVersion(movie.getVersion());
        price.setMovieVersionKey(SeatPriceCanonicalizer.key(movie.getVersion())); price.setPrice(new BigDecimal("100000"));
        price.setValidFrom(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))); price.setStatus("ACTIVE");
        price.setOrigin("ADMIN_APPROVED"); prices.saveAndFlush(price);
        return new Fixture(showtime.getId(), seat.getId());
    }

    private Member member() {
        Role role = roles.findByCode("MEMBER").orElseThrow();
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = new User(); user.setUsername("vn" + key); user.setPasswordHash("test-hash");
        user.setFullName("VNPAY Test Member"); user.setStatus(UserStatus.ACTIVE); user.setRole(role);
        user = users.saveAndFlush(user);
        Member member = new Member(); member.setUser(user); member.setMemberCode("VN" + key);
        return members.saveAndFlush(member);
    }

    private record Fixture(Long showtimeId, Long seatId) {}
}

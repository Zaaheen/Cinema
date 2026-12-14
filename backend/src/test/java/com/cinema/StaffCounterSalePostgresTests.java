package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cinema.dto.booking.BookingResponse;
import com.cinema.dto.booking.CreateBookingRequest;
import com.cinema.dto.booking.CreateCounterSaleRequest;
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
import com.cinema.repository.MemberRepository;
import com.cinema.repository.MovieRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.PointTransactionRepository;
import com.cinema.repository.RoleRepository;
import com.cinema.repository.RoomRepository;
import com.cinema.repository.SeatPriceRepository;
import com.cinema.repository.SeatRepository;
import com.cinema.repository.ShowtimeRepository;
import com.cinema.repository.TicketRepository;
import com.cinema.repository.UserRepository;
import com.cinema.security.JwtService;
import com.cinema.service.BookingCheckoutService;
import com.cinema.service.BookingService;
import com.cinema.service.PointLedgerService;
import com.cinema.service.SeatPriceCanonicalizer;
import com.cinema.service.VnpayCallbackService;
import com.cinema.service.VnpayPaymentService;
import com.cinema.service.VnpaySignatureService;
import com.cinema.service.staff.StaffSaleHistoryService;
import com.cinema.service.staff.StaffSalesReportService;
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
import org.springframework.http.MediaType;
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
class StaffCounterSalePostgresTests {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cinema_staff_counter_sale_test")
            .withUsername("cinema")
            .withPassword("cinema");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.jwt.secret", () -> "staff-counter-test-jwt-secret-0123456789abcdef");
        registry.add("vnpay.enabled", () -> true);
        registry.add("vnpay.tmn-code", () -> "TEST1234");
        registry.add("vnpay.hash-secret", () -> "vnpay-unit-test-secret-not-a-real-credential");
    }

    @Autowired private BookingService bookingService;
    @Autowired private BookingCheckoutService checkoutService;
    @Autowired private PointLedgerService pointLedger;
    @Autowired private StaffSalesReportService reportService;
    @Autowired private StaffSaleHistoryService historyService;
    @Autowired private VnpayPaymentService paymentService;
    @Autowired private VnpayCallbackService callbackService;
    @Autowired private VnpaySignatureService signature;
    @Autowired private BookingRepository bookings;
    @Autowired private PaymentRepository payments;
    @Autowired private PointTransactionRepository pointTransactions;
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
    void staffRoutesEnforceRolesAndCounterBookingsEnforceOwnership() throws Exception {
        Fixture fixture = fixture();
        User employeeA = employee();
        User employeeB = employee();
        User admin = admin();
        Member member = member();
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();
        String body = """
                {"showtimeId":%d,"seatIds":[%d],"customerContact":null}
                """.formatted(fixture.showtimeId(), fixture.seatId());

        mvc.perform(post("/api/v1/staff/ticket-sales/holds")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/staff/ticket-sales/holds")
                        .header("Authorization", bearer(member.getUser()))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        BookingResponse held = bookingService.createCounterSale(employeeA.getUsername(),
                new CreateCounterSaleRequest(fixture.showtimeId(), List.of(fixture.seatId()), null));
        assertEquals("COUNTER", held.channel());
        assertEquals("PENDING_PAYMENT", held.status());
        assertEquals("HELD", held.seats().getFirst().status());
        assertEquals(employeeA.getFullName(), held.employeeName());

        BusinessException hidden = assertThrows(BusinessException.class,
                () -> bookingService.getCounterSale(employeeB.getUsername(), held.id()));
        assertEquals(404, hidden.getStatus().value());
        mvc.perform(get("/api/v1/staff/ticket-sales/{id}", held.id())
                        .header("Authorization", bearer(employeeB)))
                .andExpect(status().isNotFound());
        BusinessException notCreator = assertThrows(BusinessException.class,
                () -> bookingService.confirmCounterSale(employeeB.getUsername(), held.id()));
        assertEquals(403, notCreator.getStatus().value());
        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/confirm", held.id())
                        .header("Authorization", bearer(employeeB)))
                .andExpect(status().isForbidden());
        BusinessException checkoutDenied = assertThrows(BusinessException.class,
                () -> checkoutService.updateCounter(employeeB.getUsername(), held.id(),
                        new com.cinema.dto.booking.CheckoutRequest(List.of(), null, 0)));
        assertEquals(404, checkoutDenied.getStatus().value());

        // APPROVED 10/12/2026: ADMIN may checkout another employee's booking
        // while it is PENDING_PAYMENT, the hold is valid and no payment
        // attempt exists yet (raw response, no ApiResponse envelope).
        mvc.perform(put("/api/v1/staff/ticket-sales/{id}/checkout", held.id())
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"combos\":[],\"promotionId\":null,\"pointsUsed\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        BookingResponse paid = bookingService.confirmCounterSale(employeeA.getUsername(), held.id());
        assertEquals("PAID", paid.status());
        assertEquals("CASH", paid.latestPaymentMethod());
        assertEquals("SUCCESS", paid.latestPaymentStatus());
        assertEquals(1, paid.tickets().size());
        assertEquals("ISSUED", paid.tickets().getFirst().status());
        assertEquals("CONFIRMED", paid.seats().getFirst().status());
        assertEquals(1, payments.findByBookingIdOrderByCreatedAtDescIdDesc(held.id()).size());
        assertEquals(employeeA.getId(),
                bookings.findById(held.id()).orElseThrow().getConfirmedByUser().getId());
        assertNotNull(bookings.findById(held.id()).orElseThrow().getConfirmedAt());

        BookingResponse retried = bookingService.confirmCounterSale(employeeA.getUsername(), held.id());
        assertEquals(paid.id(), retried.id());
        assertEquals(1, payments.findByBookingIdOrderByCreatedAtDescIdDesc(held.id()).size());
        assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(held.id()).size());

        var ownReport = reportService.getMySalesSummary(employeeA.getUsername(),
                Instant.now().minusSeconds(3600), Instant.now().plusSeconds(3600));
        assertEquals(1L, ownReport.totalCreatedBookings());
        assertEquals(1L, ownReport.totalConfirmedCashBookings());
        assertEquals(0, new BigDecimal("100000").compareTo(ownReport.createdRevenue()));
        assertEquals(0, new BigDecimal("100000").compareTo(ownReport.confirmedCashRevenue()));

        var otherReport = reportService.getMySalesSummary(employeeB.getUsername(),
                Instant.now().minusSeconds(3600), Instant.now().plusSeconds(3600));
        assertEquals(0L, otherReport.totalCreatedBookings());
        assertEquals(0L, otherReport.totalConfirmedCashBookings());

        // APPROVED 10/12/2026: ADMIN xem và xác nhận mọi đơn bán tại quầy.
        mvc.perform(get("/api/v1/staff/ticket-sales/{id}", held.id())
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(held.id()));

        Fixture adminFixture = fixture();
        BookingResponse adminHeld = bookingService.createCounterSale(
                employeeA.getUsername(),
                new CreateCounterSaleRequest(adminFixture.showtimeId(),
                        List.of(adminFixture.seatId()), null));
        mvc.perform(post("/api/v1/staff/ticket-sales/{id}/confirm", adminHeld.id())
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.latestPaymentMethod").value("CASH"));
        assertEquals(admin.getId(),
                bookings.findById(adminHeld.id()).orElseThrow().getConfirmedByUser().getId());
        assertEquals(1,
                payments.findByBookingIdOrderByCreatedAtDescIdDesc(adminHeld.id()).size());
        assertEquals(1,
                tickets.findByBookingSeatBookingIdOrderByIdAsc(adminHeld.id()).size());

        var adminReport = reportService.getMySalesSummary(admin.getUsername(),
                Instant.now().minusSeconds(3600), Instant.now().plusSeconds(3600));
        assertEquals(0L, adminReport.totalCreatedBookings());
        assertEquals(1L, adminReport.totalConfirmedCashBookings());
        assertEquals(0, new BigDecimal("100000").compareTo(adminReport.confirmedCashRevenue()));
    }

    @Test
    void counterCashSaleEarnsMemberPointsOnlyOnce() {
        Fixture fixture = fixture();
        User employee = employee();
        Member member = member();

        BookingResponse held = bookingService.createCounterSale(employee.getUsername(),
                new CreateCounterSaleRequest(fixture.showtimeId(), List.of(fixture.seatId()),
                        member.getUser().getPhone()));
        bookingService.confirmCounterSale(employee.getUsername(), held.id());
        assertEquals(5, pointLedger.balance(member.getId()));
        assertEquals(5, pointTransactions.findByBookingIdAndType(held.id(), "EARN")
                .orElseThrow().getPoints());

        bookingService.confirmCounterSale(employee.getUsername(), held.id());
        assertEquals(5, pointLedger.balance(member.getId()));
        assertEquals(1, pointLedger.history(member.getId()).stream()
                .filter(entry -> "EARN".equals(entry.getType()))
                .count());
        assertEquals(1, payments.findByBookingIdOrderByCreatedAtDescIdDesc(held.id()).size());
        assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(held.id()).size());
    }

    @Test
    void counterVnpayPaymentIsEmployeePrivateAndIssuesOneTicket() {
        Fixture fixture = fixture();
        User employeeA = employee();
        User employeeB = employee();
        Member member = member();

        BookingResponse held = bookingService.createCounterSale(employeeA.getUsername(),
                new CreateCounterSaleRequest(fixture.showtimeId(), List.of(fixture.seatId()),
                        member.getUser().getPhone()));
        var attempt = paymentService.createCounter(employeeA.getUsername(), held.id(), "127.0.0.1");
        assertEquals("PENDING", attempt.status());
        assertEquals(held.id(), attempt.bookingId());

        BusinessException notOwner = assertThrows(BusinessException.class,
                () -> paymentService.createCounter(employeeB.getUsername(), held.id(), "127.0.0.1"));
        assertEquals(404, notOwner.getStatus().value());

        // APPROVED 10/12/2026: ADMIN gets the same 404 contract when creating
        // a counter VNPAY payment for another employee's booking.
        BusinessException adminNotCreator = assertThrows(BusinessException.class,
                () -> paymentService.createCounter(admin().getUsername(), held.id(), "127.0.0.1"));
        assertEquals(404, adminNotCreator.getStatus().value());
        assertEquals("BOOKING_NOT_FOUND", adminNotCreator.getMessage());

        Payment payment = payments.findById(attempt.paymentId()).orElseThrow();
        Map<String, String> callback = callback(payment.getProviderReference(), "10000000",
                uniqueTransactionNo());
        assertEquals("00", callbackService.ipn(callback).RspCode());
        assertEquals("PAID", bookings.findById(held.id()).orElseThrow().getStatus());
        assertEquals("SUCCESS", payments.findById(attempt.paymentId()).orElseThrow().getStatus());
        assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(held.id()).size());
        assertEquals(5, pointLedger.balance(member.getId()));
        assertThrows(BusinessException.class,
                () -> paymentService.createCounter(employeeA.getUsername(), held.id(), "127.0.0.1"));

        assertEquals("02", callbackService.ipn(callback).RspCode());
        assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(held.id()).size());
        assertEquals(5, pointLedger.balance(member.getId()));
    }

    @Test
    void counterConfirmationRejectsInvalidStateAndUnknownMember() {
        Fixture fixture = fixture();
        Fixture onlineFixture = fixture();
        User employee = employee();
        Member member = member();

        BookingResponse online = bookingService.create(member.getUser().getUsername(),
                new CreateBookingRequest(onlineFixture.showtimeId(), List.of(onlineFixture.seatId())));
        BusinessException onlineError = assertThrows(BusinessException.class,
                () -> bookingService.confirmCounterSale(employee.getUsername(), online.id()));
        assertEquals(400, onlineError.getStatus().value());
        assertEquals("NOT_COUNTER_BOOKING", onlineError.getMessage());

        BusinessException unknownMember = assertThrows(BusinessException.class,
                () -> bookingService.createCounterSale(employee.getUsername(),
                        new CreateCounterSaleRequest(fixture.showtimeId(), List.of(fixture.seatId()),
                                "unknown-customer@example.test")));
        assertEquals(404, unknownMember.getStatus().value());
        assertEquals("CUSTOMER_MEMBER_NOT_FOUND", unknownMember.getMessage());

        BookingResponse expired = bookingService.createCounterSale(employee.getUsername(),
                new CreateCounterSaleRequest(fixture.showtimeId(), List.of(fixture.seatId()), null));
        Booking booking = bookings.findById(expired.id()).orElseThrow();
        booking.setExpiresAt(Instant.now().minusSeconds(1));
        bookings.saveAndFlush(booking);
        BusinessException expiredError = assertThrows(BusinessException.class,
                () -> bookingService.confirmCounterSale(employee.getUsername(), expired.id()));
        assertEquals(409, expiredError.getStatus().value());
        assertEquals("BOOKING_HOLD_EXPIRED", expiredError.getMessage());
        assertTrue(payments.findByBookingIdOrderByCreatedAtDescIdDesc(expired.id()).isEmpty());
        assertTrue(tickets.findByBookingSeatBookingIdOrderByIdAsc(expired.id()).isEmpty());
    }

    @Test
    void concurrentCounterHoldsAllowOnlyOneSeatWinner() throws Exception {
        Fixture fixture = fixture();
        User employeeA = employee();
        User employeeB = employee();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() ->
                    holdResult(employeeA.getUsername(), fixture, ready, start));
            Future<String> second = pool.submit(() ->
                    holdResult(employeeB.getUsername(), fixture, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<String> results = List.of(first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter("CREATED"::equals).count());
            assertEquals(1, results.stream().filter("CONFLICT"::equals).count());
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentCashConfirmationCreatesOnePaymentAndOneTicket() throws Exception {
        Fixture fixture = fixture();
        User employee = employee();
        Member member = member();
        BookingResponse held = bookingService.createCounterSale(employee.getUsername(),
                new CreateCounterSaleRequest(fixture.showtimeId(), List.of(fixture.seatId()),
                        member.getUser().getPhone()));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() ->
                    confirmResult(employee.getUsername(), held.id(), ready, start));
            Future<String> second = pool.submit(() ->
                    confirmResult(employee.getUsername(), held.id(), ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<String> results = List.of(first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS));
            // APPROVED 10/12/2026: the winner confirms; the competing request may get
            // 409 BOOKING_SEATS_NOT_HELD, but no payment, ticket or point entry is
            // duplicated.
            assertTrue(results.contains("PAID"), results.toString());
            assertTrue(results.stream().allMatch(result -> "PAID".equals(result)
                            || "CONFLICT:BOOKING_SEATS_NOT_HELD".equals(result)),
                    results.toString());
            assertEquals("PAID", bookings.findById(held.id()).orElseThrow().getStatus());
            assertEquals(1, payments.findByBookingIdOrderByCreatedAtDescIdDesc(held.id()).size());
            assertEquals(1, tickets.findByBookingSeatBookingIdOrderByIdAsc(held.id()).size());
            assertEquals(5, pointLedger.balance(member.getId()));
            assertTrue(pointTransactions.findByBookingIdAndType(held.id(), "EARN").isPresent());
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void missingEmployeeProfileIsForbiddenNotServerError() {
        // APPROVED 10/12/2026: no employee profile -> 403 EMPLOYEE_NOT_FOUND
        // on summary, history and counter-VNPAY (previously 500 / 200 / 404).
        Instant from = Instant.now().minusSeconds(3600);
        Instant to = Instant.now().plusSeconds(3600);

        BusinessException summaryError = assertThrows(BusinessException.class,
                () -> reportService.getMySalesSummary("ghost-employee", from, to));
        assertEquals(403, summaryError.getStatus().value());
        assertEquals("EMPLOYEE_NOT_FOUND", summaryError.getMessage());

        BusinessException historyError = assertThrows(BusinessException.class,
                () -> historyService.getMySaleHistory("ghost-employee", from, to));
        assertEquals(403, historyError.getStatus().value());
        assertEquals("EMPLOYEE_NOT_FOUND", historyError.getMessage());

        BusinessException vnpayError = assertThrows(BusinessException.class,
                () -> paymentService.createCounter("ghost-employee", 999999L, "127.0.0.1"));
        assertEquals(403, vnpayError.getStatus().value());
        assertEquals("EMPLOYEE_NOT_FOUND", vnpayError.getMessage());
    }

    @Test
    void salesReportDateValidationReturns400ForEqualAndReversedRanges() throws Exception {
        User employee = employee();
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();
        String token = bearer(employee);

        mvc.perform(get("/api/v1/staff/sales-reports/summary")
                        .header("Authorization", token)
                        .param("fromDate", "2026-01-01T00:00:00Z")
                        .param("toDate", "2026-01-02T00:00:00Z"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/staff/sales-reports/summary")
                        .header("Authorization", token)
                        .param("fromDate", "2026-01-01T00:00:00Z")
                        .param("toDate", "2026-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("INVALID_REPORT_DATE_RANGE"));
        mvc.perform(get("/api/v1/staff/sales-reports/summary")
                        .header("Authorization", token)
                        .param("fromDate", "2026-01-02T00:00:00Z")
                        .param("toDate", "2026-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("INVALID_REPORT_DATE_RANGE"));

        mvc.perform(get("/api/v1/staff/sales-reports/history")
                        .header("Authorization", token)
                        .param("fromDate", "2026-01-02T00:00:00Z")
                        .param("toDate", "2026-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("INVALID_REPORT_DATE_RANGE"));
    }

    // Quầy không bán phim COMING_SOON; kênh ONLINE giữ nguyên hành vi.
    @Test
    void counterSaleRejectsComingSoonMovieWhileOnlineStaysAllowed() {
        Fixture fixture = fixture("COMING_SOON");
        User employee = employee();
        Member member = member();

        BusinessException rejected = assertThrows(BusinessException.class,
                () -> bookingService.createCounterSale(employee.getUsername(),
                        new CreateCounterSaleRequest(fixture.showtimeId(),
                                List.of(fixture.seatId()), null)));
        assertEquals(409, rejected.getStatus().value());
        assertEquals("SHOWTIME_NOT_BOOKABLE", rejected.getMessage());
        assertFalse(bookings.existsByShowtimeId(fixture.showtimeId()));

        BookingResponse online = bookingService.create(member.getUser().getUsername(),
                new CreateBookingRequest(fixture.showtimeId(), List.of(fixture.seatId())));
        assertEquals("ONLINE", online.channel());
        assertEquals("PENDING_PAYMENT", online.status());
    }

    private String holdResult(String username, Fixture fixture,
            CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertTrue(start.await(10, TimeUnit.SECONDS));
        try {
            bookingService.createCounterSale(username,
                    new CreateCounterSaleRequest(fixture.showtimeId(),
                            List.of(fixture.seatId()), null));
            return "CREATED";
        } catch (BusinessException ex) {
            return ex.getStatus().value() == 409 ? "CONFLICT" : "UNEXPECTED:" + ex.getMessage();
        }
    }

    private String confirmResult(String username, Long bookingId,
            CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertTrue(start.await(10, TimeUnit.SECONDS));
        try {
            return bookings.findById(bookingService
                    .confirmCounterSale(username, bookingId).id()).orElseThrow().getStatus();
        } catch (BusinessException ex) {
            assertEquals(409, ex.getStatus().value());
            return "CONFLICT:" + ex.getMessage();
        }
    }

    private String uniqueTransactionNo() {
        // vnp_transaction_no is unique across successful payments, so a fixed value
        // would make this suite fail on a database that was not recreated.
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

    private Fixture fixture() {
        return fixture("NOW_SHOWING");
    }

    private Fixture fixture(String movieStatus) {
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Movie movie = new Movie();
        movie.setTitle("Counter " + key);
        movie.setVersion("2D-" + key);
        movie.setDurationMinutes(120);
        movie.setStatus(movieStatus);
        movie = movies.saveAndFlush(movie);
        Room room = new Room();
        room.setName("CT-" + key);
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

    private User employee() {
        Role role = roles.findByCode("EMPLOYEE").orElseThrow();
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = new User();
        user.setUsername("emp" + key);
        user.setPasswordHash("test-hash");
        user.setFullName("Counter Employee");
        user.setStatus(UserStatus.ACTIVE);
        user.setRole(role);
        return users.saveAndFlush(user);
    }

    private User admin() {
        Role role = roles.findByCode("ADMIN").orElseThrow();
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = new User();
        user.setUsername("adm" + key);
        user.setPasswordHash("test-hash");
        user.setFullName("Counter Admin");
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
        user.setFullName("Counter Member");
        user.setPhone("09" + key.substring(0, 8));
        user.setStatus(UserStatus.ACTIVE);
        user.setRole(role);
        user = users.saveAndFlush(user);
        Member member = new Member();
        member.setUser(user);
        member.setMemberCode("CT" + key);
        return members.saveAndFlush(member);
    }

    private record Fixture(Long showtimeId, Long seatId) {
    }
}

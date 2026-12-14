
package com.cinema.service;

import com.cinema.dto.booking.BookingResponse;
import com.cinema.dto.booking.CreateBookingRequest;
import com.cinema.dto.booking.CreateCounterSaleRequest;
import com.cinema.dto.booking.TicketResponse;
import com.cinema.entity.Booking;
import com.cinema.entity.BookingSeat;
import com.cinema.entity.Member;
import com.cinema.entity.Seat;
import com.cinema.entity.Showtime;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.entity.Payment;
import com.cinema.entity.Ticket;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.BookingSeatRepository;
import com.cinema.repository.BookingComboRepository;
import com.cinema.repository.BookingPromotionRepository;
import com.cinema.repository.MemberRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.SeatRepository;
import com.cinema.repository.ShowtimeRepository;
import com.cinema.repository.TicketRepository;
import com.cinema.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final BookingSeatRepository bookingSeats;
    private final BookingComboRepository bookingCombos;
    private final BookingPromotionRepository bookingPromotions;
    private final MemberRepository members;
    private final SeatRepository seats;
    private final ShowtimeRepository showtimes;
    private final TicketRepository tickets;
    private final PaymentRepository payments;
    private final PricingService pricing;
    private final UserRepository users;
    private final PointLedgerService points;

    public BookingService(
            BookingRepository bookings,
            BookingSeatRepository bookingSeats,
            BookingComboRepository bookingCombos,
            BookingPromotionRepository bookingPromotions,
            MemberRepository members,
            SeatRepository seats,
            ShowtimeRepository showtimes,
            TicketRepository tickets,
            PaymentRepository payments,
            PricingService pricing,
            UserRepository users,
            PointLedgerService points) {

        this.bookings = bookings;
        this.bookingSeats = bookingSeats;
        this.bookingCombos = bookingCombos;
        this.bookingPromotions = bookingPromotions;
        this.members = members;
        this.seats = seats;
        this.showtimes = showtimes;
        this.tickets = tickets;
        this.payments = payments;
        this.pricing = pricing;
        this.users = users;
        this.points = points;
    }

    // =====================================================
    // 1. TẠO BOOKING ONLINE
    // =====================================================

    @Transactional
    public BookingResponse create(String username, CreateBookingRequest request) {

        Member member = members.findByUserUsername(username)
                .orElseThrow(() ->
                        BusinessException.forbidden("MEMBER_REQUIRED"));

        return createBooking(
                request.showtimeId(),
                request.seatIds(),
                member,
                "ONLINE",
                null
        );
    }

    // =====================================================
    // 2. TẠO BOOKING BÁN TẠI QUẦY
    // =====================================================

    @Transactional
    public BookingResponse createCounterSale(
            String employeeUsername,
            CreateCounterSaleRequest request) {

        // Tìm tài khoản nhân viên đang đăng nhập.
        User employee = users.findByUsername(employeeUsername)
                .orElseThrow(() ->
                        BusinessException.forbidden("EMPLOYEE_NOT_FOUND"));

        // Chỉ tài khoản đang hoạt động mới được bán vé.
        if (employee.getStatus() != UserStatus.ACTIVE) {
            throw BusinessException.forbidden("EMPLOYEE_ACCOUNT_NOT_ACTIVE");
        }

        // Kiểm tra vai trò nhân viên hoặc quản trị viên.
        String roleCode = employee.getRole().getCode();

        if (!"EMPLOYEE".equals(roleCode) && !"ADMIN".equals(roleCode)) {
            throw BusinessException.forbidden("EMPLOYEE_ROLE_REQUIRED");
        }

        // Tìm Member nếu khách cung cấp số điện thoại hoặc email.
        // Không nhập thông tin thì member = null.
        Member member = null;

        String customerContact = request.customerContact();

        if (customerContact != null && !customerContact.isBlank()) {

            String contact = customerContact.trim();

            member = members.findByUserPhone(contact)
                    .or(() -> members.findByUserEmail(contact))
                    .or(() -> members.findByMemberCode(contact.toUpperCase(java.util.Locale.ROOT)))
                    .orElseThrow(() ->
                            BusinessException.notFound("CUSTOMER_MEMBER_NOT_FOUND")
                    );
        }

        return createBooking(
                request.showtimeId(),
                request.seatIds(),
                member,
                "COUNTER",
                employee
        );
    }

    // =====================================================
    // 3. LOGIC TẠO BOOKING VÀ GIỮ GHẾ DÙNG CHUNG
    // =====================================================

    private BookingResponse createBooking(
            Long showtimeId,
            List<Long> seatIds,
            Member member,
            String channel,
            User employee) {

        if (seatIds == null || seatIds.isEmpty()) {
            throw BusinessException.badRequest("SEAT_REQUIRED");
        }

        // Không cho phép gửi trùng ID ghế.
        if (seatIds.size() != new HashSet<>(seatIds).size()) {
            throw BusinessException.badRequest("DUPLICATE_SEAT_ID");
        }

        // Khóa suất chiếu để tránh hai giao dịch giữ ghế
        // cùng lúc mà không kiểm soát được.
        Showtime showtime = showtimes.findByIdForUpdate(showtimeId)
                .orElseThrow(() ->
                        BusinessException.notFound("SHOWTIME_NOT_FOUND"));

        Instant now = Instant.now();

        Instant salesClose = showtime.getStartsAt()
                .minus(Duration.ofMinutes(30));

        String movieStatus = showtime.getMovie().getStatus();

        // Kênh ONLINE giữ quy tắc công khai hiện hành
        // (NOW_SHOWING hoặc COMING_SOON).
        // Quầy chỉ bán phim đã khởi chiếu (NOW_SHOWING);
        // phim COMING_SOON không được bán vé tại quầy.
        boolean movieSellable = Set.of("NOW_SHOWING", "COMING_SOON")
                .contains(movieStatus)
                && (!"COUNTER".equals(channel)
                || "NOW_SHOWING".equals(movieStatus));

        // Kiểm tra điều kiện được phép bán vé.
        if (!"SCHEDULED".equals(showtime.getStatus())
                || !"ACTIVE".equals(showtime.getRoom().getStatus())
                || !movieSellable
                || !now.isBefore(salesClose)) {

            throw BusinessException.conflict("SHOWTIME_NOT_BOOKABLE");
        }

        // Giải phóng những ghế đã hết thời gian giữ.
        expireHolds(showtime.getId(), now);

        // Tìm các ghế được chọn.
        List<Seat> selected = seats.findAllById(seatIds);

        if (selected.size() != seatIds.size()
                || selected.stream().anyMatch(seat ->
                !seat.getRoom().getId().equals(showtime.getRoom().getId())
                        || !"AVAILABLE".equals(seat.getStatus()))) {

            throw BusinessException.conflict("SEAT_NOT_AVAILABLE");
        }

        // Tạo Booking.
        Booking booking = new Booking();

        booking.setBookingCode(
                "CB" + UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 18)
        );

        // Online bắt buộc có Member.
        // Counter có thể có Member hoặc không.
        booking.setMember(member);

        booking.setShowtime(showtime);
        booking.setStatus("PENDING_PAYMENT");

        // Phân biệt nguồn bán vé.
        booking.setChannel(channel);

        // Chỉ đơn bán tại quầy mới có nhân viên tạo.
        booking.setCreatedByUser(employee);

        booking.setDiscountAmount(BigDecimal.ZERO);
        booking.setPointsUsed(0);

        // Giữ ghế tối đa 5 phút.
        // Không được vượt quá thời điểm đóng bán vé.
        Instant holdExpiry = now.plus(Duration.ofMinutes(5));

        booking.setExpiresAt(
                holdExpiry.isBefore(salesClose)
                        ? holdExpiry
                        : salesClose
        );

        // Tính và lưu giá tại thời điểm khách chọn ghế.
        BigDecimal total = BigDecimal.ZERO;

        Map<Long, BigDecimal> priceSnapshot = new HashMap<>();

        for (Seat seat : selected) {

            BigDecimal unitPrice =
                    pricing.resolveSeatPrice(showtime, seat).amount();

            priceSnapshot.put(seat.getId(), unitPrice);

            total = total.add(unitPrice);
        }

        if (total.signum() <= 0) {
            throw BusinessException.conflict("BOOKING_AMOUNT_NOT_PAYABLE");
        }

        try {
            VnpayAmount.encode(total);
        } catch (IllegalArgumentException ex) {
            throw BusinessException.conflict("BOOKING_AMOUNT_NOT_PAYABLE");
        }

        booking.setSubtotal(total);
        booking.setTotalAmount(total);

        bookings.save(booking);

        // Tạo BookingSeat ở trạng thái HELD.
        try {

            for (Seat seat : selected) {

                BookingSeat held = new BookingSeat();

                held.setBooking(booking);
                held.setShowtime(showtime);
                held.setSeat(seat);
                held.setUnitPrice(priceSnapshot.get(seat.getId()));
                held.setStatus("HELD");

                bookingSeats.save(held);
            }

            bookingSeats.flush();

        } catch (DataIntegrityViolationException ex) {

            // Unique index ngăn hai giao dịch giữ cùng một ghế.
            throw BusinessException.conflict("SEAT_ALREADY_HELD");
        }

        return response(booking);
    }

    // =====================================================
    // 4. LẤY CHI TIẾT BOOKING ONLINE
    // =====================================================

    @Transactional(readOnly = true)
    public BookingResponse get(String username, Long id) {
        return response(owned(username, id));
    }

    @Transactional(readOnly = true)
    public BookingResponse getCounterSale(
            String employeeUsername,
            Long bookingId) {

        // 1. Tìm nhân viên đang đăng nhập.
        User employee = users.findByUsername(employeeUsername)
                .orElseThrow(() ->
                        BusinessException.forbidden("EMPLOYEE_NOT_FOUND"));

        // 2. Kiểm tra tài khoản nhân viên còn hoạt động.
        if (employee.getStatus() != UserStatus.ACTIVE) {
            throw BusinessException.forbidden(
                    "EMPLOYEE_ACCOUNT_NOT_ACTIVE");
        }

        // 3. Kiểm tra quyền EMPLOYEE hoặc ADMIN.
        String roleCode = employee.getRole().getCode();

        if (!"EMPLOYEE".equals(roleCode)
                && !"ADMIN".equals(roleCode)) {
            throw BusinessException.forbidden(
                    "EMPLOYEE_ROLE_REQUIRED");
        }

        // 4. Tìm đơn bán vé.
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() ->
                        BusinessException.notFound("BOOKING_NOT_FOUND"));

        // 5. Chỉ cho phép tra cứu đơn bán tại quầy.
        if (!"COUNTER".equals(booking.getChannel())) {
            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        // 6. Kiểm tra nhân viên tạo đơn.
        if (booking.getCreatedByUser() == null) {
            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        boolean isCreator = employeeUsername.equals(
                booking.getCreatedByUser().getUsername());

        boolean isAdmin = "ADMIN".equals(roleCode);

        if (!isCreator && !isAdmin) {
            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        // 7. Trả về thông tin đơn bán vé.
        return response(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> mine(String username) {
        return bookings.findByMemberUserUsernameOrderByCreatedAtDesc(username)
                .stream()
                .map(this::response)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> tickets(String username, Long id) {

        owned(username, id);

        return tickets.findByBookingSeatBookingIdOrderByIdAsc(id)
                .stream()
                .map(ticket -> {

                    Seat seat = ticket.getBookingSeat().getSeat();

                    return new TicketResponse(
                            ticket.getId(),
                            ticket.getTicketCode(),
                            seat.getRowLabel() + seat.getSeatNumber(),
                            ticket.getStatus(),
                            ticket.getIssuedAt()
                    );
                })
                .toList();
    }

    // =====================================================
    // 5. KIỂM TRA BOOKING CỦA MEMBER
    // =====================================================

    private Booking owned(String username, Long id) {

        Booking booking = bookings.findById(id)
                .orElseThrow(() ->
                        BusinessException.notFound("BOOKING_NOT_FOUND"));

        if (!"ONLINE".equals(booking.getChannel())
                || booking.getMember() == null
                || booking.getMember().getUser() == null
                || !booking.getMember().getUser().getUsername().equals(username)) {

            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        return booking;
    }

    // =====================================================
    // 6. CHUYỂN BOOKING THÀNH RESPONSE
    // =====================================================


    private BookingResponse response(Booking booking) {

        // 1. Danh sách ghế trong Booking
        List<BookingResponse.SeatItem> items =
                bookingSeats.findByBookingIdOrderByIdAsc(booking.getId())
                        .stream()
                        .map(item -> new BookingResponse.SeatItem(
                                item.getSeat().getId(),
                                item.getSeat().getRowLabel()
                                        + item.getSeat().getSeatNumber(),
                                item.getSeat().getSeatType(),
                                item.getUnitPrice(),
                                item.getStatus()
                        ))
                        .toList();

        // 2. Danh sách vé đã phát hành
        List<BookingResponse.TicketItem> ticketItems =
                tickets.findByBookingSeatBookingIdOrderByIdAsc(booking.getId())
                        .stream()
                        .map(ticket -> {
                            Seat seat = ticket.getBookingSeat().getSeat();

                            String seatLabel = seat.getRowLabel()
                                    + seat.getSeatNumber();

                            return new BookingResponse.TicketItem(
                                    ticket.getId(),
                                    ticket.getTicketCode(),
                                    seatLabel,
                                    ticket.getStatus(),
                                    ticket.getIssuedAt()
                            );
                        })
                        .toList();

        // 3. Lấy thông tin suất chiếu
        Showtime showtime = booking.getShowtime();

        // 4. Lấy giao dịch thanh toán mới nhất
        Payment latestPayment =
                payments.findByBookingIdOrderByCreatedAtDescIdDesc(booking.getId())
                        .stream()
                        .findFirst()
                        .orElse(null);

        String latestPaymentStatus = latestPayment == null
                ? null
                : latestPayment.getStatus();

        String latestPaymentMethod = latestPayment == null
                ? null
                : latestPayment.getMethod();

        // 5. Lấy tên nhân viên tạo đơn
        String employeeName = booking.getCreatedByUser() == null
                ? null
                : booking.getCreatedByUser().getFullName();

        // 6. Lấy danh sách combo
        var comboItems =
                bookingCombos.findByBookingIdOrderByIdAsc(booking.getId())
                        .stream()
                        .map(line -> new BookingResponse.ComboItem(
                                line.getCombo().getId(),
                                line.getNameSnapshot(),
                                line.getQuantity(),
                                line.getUnitPrice()
                        ))
                        .toList();

        // 7. Lấy mã khuyến mãi
        Long promotionId = bookingPromotions.findByBookingId(booking.getId())
                .map(applied -> applied.getPromotion().getId())
                .orElse(null);

        // 8. Trả dữ liệu về BookingResponse
        return new BookingResponse(
                booking.getId(),
                booking.getBookingCode(),
                booking.getStatus(),
                showtime.getId(),
                showtime.getMovie().getTitle(),
                showtime.getMovie().getPosterUrl(),
                showtime.getRoom().getName(),
                showtime.getStartsAt(),
                booking.getExpiresAt(),
                booking.getSubtotal(),
                booking.getDiscountAmount(),
                booking.getComboSubtotal(),
                booking.getPointsUsed(),
                booking.getPointsDiscountAmount(),
                booking.getTotalAmount(),
                promotionId,
                comboItems,
                latestPaymentStatus,
                payments.existsByBookingIdAndStatus(
                        booking.getId(), "RECONCILIATION_REQUIRED"),
                items,
                booking.getChannel(),
                employeeName,
                latestPaymentMethod,
                ticketItems
        );
    }

    // =====================================================
    // 7. GIẢI PHÓNG GHẾ HẾT HẠN
    // =====================================================

    private void expireHolds(Long showtimeId, Instant now) {

        for (Booking expired : bookings.findExpiredHolds(showtimeId, now)) {

            expired.setStatus("EXPIRED");

            for (BookingSeat item :
                    bookingSeats.findByBookingIdOrderByIdAsc(expired.getId())) {

                if ("HELD".equals(item.getStatus())) {
                    item.setStatus("EXPIRED");
                }
            }
        }

        bookingSeats.flush();
    }
    // =====================================================
// 8. XÁC NHẬN BÁN VÉ TẠI QUẦY BẰNG TIỀN MẶT
// =====================================================


    @Transactional
    public BookingResponse confirmCounterSale(
            String employeeUsername,
            Long bookingId) {

        // BƯỚC 1: Kiểm tra nhân viên đăng nhập.
        User employee = users.findByUsername(employeeUsername)
                .orElseThrow(() ->
                        BusinessException.forbidden("EMPLOYEE_NOT_FOUND"));

        if (employee.getStatus() != UserStatus.ACTIVE) {
            throw BusinessException.forbidden(
                    "EMPLOYEE_ACCOUNT_NOT_ACTIVE");
        }

        String roleCode = employee.getRole().getCode();

        if (!"EMPLOYEE".equals(roleCode)
                && !"ADMIN".equals(roleCode)) {
            throw BusinessException.forbidden(
                    "EMPLOYEE_ROLE_REQUIRED");
        }

        // BƯỚC 2: Tìm Booking để biết suất chiếu.
        Booking existingBooking = bookings.findById(bookingId)
                .orElseThrow(() ->
                        BusinessException.notFound("BOOKING_NOT_FOUND"));

        Long showtimeId = existingBooking.getShowtime().getId();

        // BƯỚC 3: Khóa suất chiếu.
        // Đồng bộ thứ tự khóa với phương thức createBooking().
        showtimes.findByIdForUpdate(showtimeId)
                .orElseThrow(() ->
                        BusinessException.notFound("SHOWTIME_NOT_FOUND"));

        // BƯỚC 4: Khóa Booking để tránh xác nhận hai lần đồng thời.
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() ->
                        BusinessException.notFound("BOOKING_NOT_FOUND"));

        // BƯỚC 5: Chỉ cho phép xác nhận đơn COUNTER.
        if (!"COUNTER".equals(booking.getChannel())) {
            throw BusinessException.badRequest(
                    "NOT_COUNTER_BOOKING");
        }

        // BƯỚC 6: Kiểm tra người tạo đơn.
        if (booking.getCreatedByUser() == null) {
            throw BusinessException.conflict(
                    "BOOKING_CREATOR_NOT_FOUND");
        }

        boolean isCreator = employeeUsername.equals(
                booking.getCreatedByUser().getUsername());

        boolean isAdmin = "ADMIN".equals(roleCode);

        if (!isCreator && !isAdmin) {
            throw BusinessException.forbidden(
                    "NOT_BOOKING_CREATOR");
        }

        // BƯỚC 7: Nếu đơn đã thanh toán, không tạo lại Payment và Ticket.
        if ("PAID".equals(booking.getStatus())) {

            List<Payment> bookingPayments =
                    payments.findByBookingIdOrderByCreatedAtDescIdDesc(
                            bookingId);

            boolean hasSuccessfulCashPayment =
                    bookingPayments.stream()
                            .anyMatch(payment ->
                                    "CASH".equals(payment.getMethod())
                                            && "SUCCESS".equals(payment.getStatus()));

            List<BookingSeat> paidSeats =
                    bookingSeats.findByBookingIdOrderByIdAsc(bookingId);

            List<Ticket> issuedTickets =
                    tickets.findByBookingSeatBookingIdOrderByIdAsc(
                            bookingId);

            boolean allSeatsConfirmed =
                    !paidSeats.isEmpty()
                            && paidSeats.stream()
                            .allMatch(seat ->
                                    "CONFIRMED".equals(seat.getStatus()));

            if (!hasSuccessfulCashPayment
                    || !allSeatsConfirmed
                    || issuedTickets.size() != paidSeats.size()) {

                throw BusinessException.conflict(
                        "COUNTER_BOOKING_REQUIRES_RECONCILIATION");
            }

            return response(booking);
        }

        // BƯỚC 8: Đơn phải đang chờ thanh toán.
        if (!"PENDING_PAYMENT".equals(booking.getStatus())) {
            throw BusinessException.conflict(
                    "BOOKING_NOT_PENDING_PAYMENT");
        }

        Instant now = Instant.now();

        // BƯỚC 9: Kiểm tra thời hạn giữ ghế.
        if (booking.getExpiresAt() == null
                || !now.isBefore(booking.getExpiresAt())) {

            throw BusinessException.conflict(
                    "BOOKING_HOLD_EXPIRED");
        }

        // BƯỚC 10: Kiểm tra các ghế vẫn đang được giữ.
        List<BookingSeat> selectedSeats =
                bookingSeats.findByBookingIdOrderByIdAsc(bookingId);

        if (selectedSeats.isEmpty()
                || selectedSeats.stream()
                .anyMatch(seat ->
                        !"HELD".equals(seat.getStatus()))) {

            throw BusinessException.conflict(
                    "BOOKING_SEATS_NOT_HELD");
        }

        // BƯỚC 11: Kiểm tra số tiền thanh toán.
        if (booking.getTotalAmount() == null
                || booking.getTotalAmount().signum() <= 0) {

            throw BusinessException.conflict(
                    "BOOKING_AMOUNT_NOT_PAYABLE");
        }

        // BƯỚC 12: Tạo giao dịch thanh toán tiền mặt.
        Payment payment = new Payment();

        payment.setBooking(booking);
        payment.setMethod("CASH");
        payment.setAmount(booking.getTotalAmount());
        payment.setStatus("SUCCESS");
        payment.setCurrency("VND");
        payment.setPaidAt(now);

        payments.save(payment);

        // BƯỚC 13: Xác nhận ghế và tạo vé.
        for (BookingSeat bookingSeat : selectedSeats) {

            bookingSeat.setStatus("CONFIRMED");

            Ticket ticket = new Ticket();

            ticket.setBookingSeat(bookingSeat);

            ticket.setTicketCode(
                    "T" + UUID.randomUUID()
                            .toString()
                            .replace("-", "")
                            .substring(0, 28)
            );

            ticket.setStatus("ISSUED");

            tickets.save(ticket);
        }

        // BƯỚC 14: Đánh dấu Booking đã thanh toán.
        booking.setStatus("PAID");
        // Ghi nhận nhân viên trực tiếp xác nhận thanh toán tiền mặt.
        booking.setConfirmedByUser(employee);
        booking.setConfirmedAt(now);

        // BƯỚC 15: Nếu khách là Member thì ghi nhận điểm.
        // Khách vãng lai không có Member nên bỏ qua.
        if (booking.getMember() != null) {
            points.recordPaid(booking);
        }

        // BƯỚC 16: Trả thông tin Booking.
        return response(booking);
    }

}

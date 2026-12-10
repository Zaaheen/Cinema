
package com.cinema.service;

import com.cinema.config.VnpayProperties;
import com.cinema.dto.payment.CreatePaymentResponse;
import com.cinema.dto.payment.PaymentStatusResponse;
import com.cinema.entity.Booking;
import com.cinema.entity.BookingSeat;
import com.cinema.entity.Payment;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.BookingSeatRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.TicketRepository;
import com.cinema.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VnpayPaymentService {

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                    .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final VnpayProperties properties;
    private final VnpaySignatureService signature;
    private final BookingRepository bookings;
    private final BookingSeatRepository bookingSeats;
    private final PaymentRepository payments;
    private final TicketRepository tickets;
    private final UserRepository users;

    public VnpayPaymentService(
            VnpayProperties properties,
            VnpaySignatureService signature,
            BookingRepository bookings,
            BookingSeatRepository bookingSeats,
            PaymentRepository payments,
            TicketRepository tickets,
            UserRepository users) {

        this.properties = properties;
        this.signature = signature;
        this.bookings = bookings;
        this.bookingSeats = bookingSeats;
        this.payments = payments;
        this.tickets = tickets;
        this.users = users;
    }

    // =====================================================
    // THANH TOÁN VNPAY CHO KHÁCH HÀNG ĐẶT VÉ ONLINE
    // =====================================================

    @Transactional
    public CreatePaymentResponse create(
            String username,
            Long bookingId,
            String remoteAddress) {

        if (!properties.enabled()) {
            throw BusinessException.serviceUnavailable("VNPAY_SANDBOX_DISABLED");
        }

        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> BusinessException.notFound("BOOKING_NOT_FOUND"));

        requireOwner(booking, username);

        return createPaymentForBooking(booking, bookingId, remoteAddress);
    }

    // =====================================================
    // THANH TOÁN VNPAY CHO NHÂN VIÊN BÁN VÉ TẠI QUẦY
    // =====================================================

    @Transactional
    public CreatePaymentResponse createCounter(
            String employeeUsername,
            Long bookingId,
            String remoteAddress) {

        // APPROVED 10/12/2026: thiếu hồ sơ nhân viên trả 403 EMPLOYEE_NOT_FOUND,
        // như các endpoint quầy còn lại, trước khi kiểm tra VNPAY đang bật hay không.
        users.findByUsername(employeeUsername)
                .orElseThrow(() ->
                        BusinessException.forbidden("EMPLOYEE_NOT_FOUND"));

        if (!properties.enabled()) {
            throw BusinessException.serviceUnavailable("VNPAY_SANDBOX_DISABLED");
        }

        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> BusinessException.notFound("BOOKING_NOT_FOUND"));

        // Booking phải được tạo từ quầy.
        if (!"COUNTER".equals(booking.getChannel())) {
            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        // APPROVED 10/12/2026: chỉ người tạo đơn được tạo VNPAY; ADMIN khác
        // người tạo cũng nhận 404 BOOKING_NOT_FOUND như contract hiện hành.
        if (booking.getCreatedByUser() == null
                || !employeeUsername.equals(booking.getCreatedByUser().getUsername())) {
            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        return createPaymentForBooking(booking, bookingId, remoteAddress);
    }

    // =====================================================
    // LOGIC TẠO PAYMENT DÙNG CHUNG CHO ONLINE VÀ COUNTER
    // =====================================================

    private CreatePaymentResponse createPaymentForBooking(
            Booking booking,
            Long bookingId,
            String remoteAddress) {

        Instant now = Instant.now();

        if (!"PENDING_PAYMENT".equals(booking.getStatus())
                || booking.getExpiresAt() == null
                || !now.isBefore(booking.getExpiresAt())) {

            throw BusinessException.conflict("BOOKING_NOT_PAYABLE");
        }

        List<BookingSeat> held =
                bookingSeats.findByBookingIdOrderByIdAsc(bookingId);

        if (held.isEmpty()
                || held.stream().anyMatch(item -> !"HELD".equals(item.getStatus()))) {

            throw BusinessException.conflict("BOOKING_SEATS_NOT_HELD");
        }

        BigDecimal snapshot = held.stream()
                .map(BookingSeat::getUnitPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal expected = snapshot
                .subtract(booking.getDiscountAmount())
                .subtract(booking.getPointsDiscountAmount())
                .add(booking.getComboSubtotal());

        if (snapshot.compareTo(booking.getSubtotal()) != 0
                || booking.getDiscountAmount().compareTo(snapshot) > 0
                || booking.getPointsDiscountAmount().compareTo(
                PointLedgerService.REDEEM_VND_PER_POINT
                        .multiply(BigDecimal.valueOf(booking.getPointsUsed()))) != 0
                || expected.compareTo(booking.getTotalAmount()) != 0) {

            throw BusinessException.conflict("BOOKING_AMOUNT_MISMATCH");
        }

        try {
            VnpayAmount.encode(expected);
        } catch (IllegalArgumentException ex) {
            throw BusinessException.conflict("BOOKING_AMOUNT_NOT_PAYABLE");
        }

        Payment payment = payments
                .findFirstByBookingIdAndStatusOrderByCreatedAtDesc(
                        bookingId, "PENDING")
                .filter(pending -> pending.getExpiresAt() != null
                        && now.isBefore(pending.getExpiresAt()))
                .orElseGet(() -> newPending(booking, now));

        return new CreatePaymentResponse(
                payment.getId(),
                bookingId,
                payment.getStatus(),
                paymentUrl(payment, remoteAddress),
                payment.getExpiresAt());
    }

    // =====================================================
    // TRA CỨU TRẠNG THÁI PAYMENT CỦA KHÁCH ONLINE
    // =====================================================

    @Transactional(readOnly = true)
    public PaymentStatusResponse get(String username, Long paymentId) {

        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> BusinessException.notFound("PAYMENT_NOT_FOUND"));

        requireOwner(payment.getBooking(), username);

        return new PaymentStatusResponse(
                payment.getId(),
                payment.getBooking().getId(),
                payment.getBooking().getBookingCode(),
                payment.getStatus(),
                payment.getBooking().getStatus(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getVnpTransactionNo(),
                payment.getResponseCode(),
                payment.getPaidAt(),
                payment.getExpiresAt(),
                !tickets.findByBookingSeatBookingIdOrderByIdAsc(
                        payment.getBooking().getId()).isEmpty());
    }

    // =====================================================
    // TẠO PAYMENT MỚI
    // =====================================================

    private Payment newPending(Booking booking, Instant now) {

        Payment payment = new Payment();

        payment.setBooking(booking);
        payment.setMethod("VNPAY");
        payment.setStatus("PENDING");
        payment.setAmount(booking.getTotalAmount());
        payment.setCurrency("VND");
        payment.setProviderReference(
                "CP" + UUID.randomUUID().toString().replace("-", ""));
        payment.setExpiresAt(booking.getExpiresAt());
        payment.setCreatedAt(now);

        return payments.save(payment);
    }

    // =====================================================
    // TẠO ĐƯỜNG DẪN THANH TOÁN VNPAY
    // =====================================================

    private String paymentUrl(Payment payment, String remoteAddress) {

        Map<String, String> params = new HashMap<>();

        params.put("vnp_Version", properties.version());
        params.put("vnp_Command", properties.command());
        params.put("vnp_TmnCode", properties.tmnCode());
        params.put("vnp_Amount", VnpayAmount.encode(payment.getAmount()));
        params.put("vnp_CurrCode", properties.currency());
        params.put("vnp_TxnRef", payment.getProviderReference());
        params.put("vnp_OrderInfo",
                "Cinema booking " + payment.getBooking().getBookingCode());
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", properties.locale());
        params.put("vnp_ReturnUrl", properties.returnUrl().toString());
        params.put("vnp_IpAddr",
                remoteAddress == null || remoteAddress.isBlank()
                        ? "127.0.0.1"
                        : remoteAddress);
        params.put("vnp_CreateDate", DATE.format(payment.getCreatedAt()));
        params.put("vnp_ExpireDate", DATE.format(payment.getExpiresAt()));

        return signature.buildPaymentUrl(params);
    }

    // =====================================================
    // KIỂM TRA BOOKING THUỘC VỀ KHÁCH HÀNG ONLINE
    // =====================================================

    private void requireOwner(Booking booking, String username) {

        if (!"ONLINE".equals(booking.getChannel())
                || booking.getMember() == null
                || booking.getMember().getUser() == null
                || !booking.getMember().getUser().getUsername().equals(username)) {

            throw BusinessException.notFound("PAYMENT_NOT_FOUND");
        }
    }
}

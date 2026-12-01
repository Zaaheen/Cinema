package com.cinema.service;

import com.cinema.config.VnpayProperties;
import com.cinema.entity.Booking;
import com.cinema.entity.BookingSeat;
import com.cinema.entity.Payment;
import com.cinema.entity.Ticket;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.BookingSeatRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.TicketRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VnpayCallbackService {
    private static final DateTimeFormatter PAY_DATE = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final ZoneId CINEMA_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final VnpayProperties properties;
    private final VnpaySignatureService signature;
    private final PaymentRepository payments;
    private final BookingRepository bookings;
    private final BookingSeatRepository bookingSeats;
    private final TicketRepository tickets;
    private final PointLedgerService points;
    private final EntityManager entityManager;

    public VnpayCallbackService(VnpayProperties properties, VnpaySignatureService signature,
            PaymentRepository payments, BookingRepository bookings, BookingSeatRepository bookingSeats,
            TicketRepository tickets, PointLedgerService points, EntityManager entityManager) {
        this.properties = properties;
        this.signature = signature;
        this.payments = payments;
        this.bookings = bookings;
        this.bookingSeats = bookingSeats;
        this.tickets = tickets;
        this.points = points;
        this.entityManager = entityManager;
    }

    @Transactional
    public IpnResult ipn(Map<String, String> params) {
        if (!properties.enabled() || !signature.verify(params)) {
            return new IpnResult("97", "Invalid signature");
        }
        if (!properties.tmnCode().equals(params.get("vnp_TmnCode"))) {
            return new IpnResult("97", "Invalid merchant");
        }
        String reference = params.get("vnp_TxnRef");
        Payment found = reference == null ? null : payments.findByProviderReference(reference).orElse(null);
        if (found == null || !"VNPAY".equals(found.getMethod())) {
            return new IpnResult("01", "Order not found");
        }
        Booking booking = bookings.findByIdForUpdate(found.getBooking().getId()).orElse(null);
        if (booking == null) {
            return new IpnResult("01", "Order not found");
        }
        entityManager.refresh(booking);
        entityManager.refresh(found);
        Payment payment = found;
        String amount = params.get("vnp_Amount");
        if (!VnpayAmount.encode(payment.getAmount()).equals(amount)) {
            return new IpnResult("04", "Invalid amount");
        }
        String responseCode = params.get("vnp_ResponseCode");
        String transactionStatus = params.get("vnp_TransactionStatus");
        String transactionNo = params.get("vnp_TransactionNo");
        if (!twoDigits(responseCode) || !twoDigits(transactionStatus)
                || transactionNo == null || !transactionNo.matches("[0-9]{1,15}")) {
            return new IpnResult("99", "Invalid transaction data");
        }
        if (payments.existsByVnpTransactionNoAndStatusIn(transactionNo,
                List.of("SUCCESS", "RECONCILIATION_REQUIRED"))) {
            return new IpnResult("02", "Transaction already recorded");
        }
        boolean paid = "00".equals(responseCode) && "00".equals(transactionStatus);
        Instant paidAt = null;
        if (paid) {
            try {
                paidAt = payDate(params.get("vnp_PayDate"));
            } catch (DateTimeParseException ex) {
                return new IpnResult("99", "Invalid payment date");
            }
        }
        boolean wasPending = "PENDING".equals(payment.getStatus());
        if (!wasPending && !(paid && List.of("FAILED", "CANCELLED", "EXPIRED").contains(payment.getStatus()))) {
            return new IpnResult("02", "Order already confirmed");
        }
        payment.setResponseCode(responseCode);
        payment.setTransactionStatus(transactionStatus);
        payment.setVnpTransactionNo(transactionNo);
        String bankCode = params.get("vnp_BankCode");
        if (bankCode != null && bankCode.length() <= 30) {
            payment.setBankCode(bankCode);
        }
        if (paid) {
            payment.setPaidAt(paidAt);
            if (!wasPending || "PAID".equals(booking.getStatus())
                    || payments.existsByBookingIdAndStatus(booking.getId(), "SUCCESS")) {
                payment.setStatus("RECONCILIATION_REQUIRED");
                if ("PENDING_PAYMENT".equals(booking.getStatus())) {
                    booking.setStatus("RECONCILIATION_REQUIRED");
                    releaseHeldSeats(booking);
                }
            } else {
                payment.setStatus("SUCCESS");
                if (canFulfill(booking)) {
                    confirm(booking);
                } else {
                    booking.setStatus("RECONCILIATION_REQUIRED");
                    releaseHeldSeats(booking);
                }
            }
        } else {
            payment.setStatus("24".equals(responseCode) ? "CANCELLED"
                    : "11".equals(responseCode) ? "EXPIRED" : "FAILED");
        }
        return new IpnResult("00", "Confirm Success");
    }

    /** Reuse the same validation and transaction as IPN when the signed browser return arrives first. */
    @Transactional
    public String processReturn(Map<String, String> params) {
        String paymentId = validatedReturnPaymentId(params);
        if (paymentId == null) {
            return null;
        }
        IpnResult result = ipn(params);
        return "00".equals(result.RspCode()) || "02".equals(result.RspCode()) ? paymentId : null;
    }

    @Transactional(readOnly = true)
    public String validatedReturnPaymentId(Map<String, String> params) {
        if (!properties.enabled() || !signature.verify(params)
                || !properties.tmnCode().equals(params.get("vnp_TmnCode"))) {
            return null;
        }
        String reference = params.get("vnp_TxnRef");
        Payment payment = reference == null ? null : payments.findByProviderReference(reference).orElse(null);
        if (payment == null || !"VNPAY".equals(payment.getMethod())
                || !VnpayAmount.encode(payment.getAmount()).equals(params.get("vnp_Amount"))) {
            return null;
        }
        return payment.getId().toString();
    }

    private static boolean twoDigits(String value) {
        return value != null && value.matches("[0-9]{2}");
    }

    private static Instant payDate(String value) {
        if (value == null || value.isBlank()) {
            return Instant.now();
        }
        return LocalDateTime.parse(value, PAY_DATE).atZone(CINEMA_ZONE).toInstant();
    }

    private boolean canFulfill(Booking booking) {
        if (!"PENDING_PAYMENT".equals(booking.getStatus()) || booking.getExpiresAt() == null
                || !Instant.now().isBefore(booking.getExpiresAt())) {
            return false;
        }
        List<BookingSeat> seats = bookingSeats.findByBookingIdOrderByIdAsc(booking.getId());
        return !seats.isEmpty() && seats.stream().allMatch(item -> "HELD".equals(item.getStatus()));
    }

    private void confirm(Booking booking) {
        for (BookingSeat item : bookingSeats.findByBookingIdOrderByIdAsc(booking.getId())) {
            item.setStatus("CONFIRMED");
            Ticket ticket = new Ticket();
            ticket.setBookingSeat(item);
            ticket.setTicketCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 28));
            ticket.setStatus("ISSUED");
            tickets.save(ticket);
        }
        booking.setStatus("PAID");
        points.recordPaid(booking);
    }

    private void releaseHeldSeats(Booking booking) {
        for (BookingSeat item : bookingSeats.findByBookingIdOrderByIdAsc(booking.getId())) {
            if ("HELD".equals(item.getStatus())) {
                item.setStatus("EXPIRED");
            }
        }
    }

    public record IpnResult(String RspCode, String Message) {}
}

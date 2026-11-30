package com.cinema.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cinema.config.VnpayProperties;
import com.cinema.entity.Booking;
import com.cinema.entity.BookingSeat;
import com.cinema.entity.Payment;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.BookingSeatRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.TicketRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class VnpayCallbackTests {
    private final VnpaySignatureService signature = Mockito.mock(VnpaySignatureService.class);
    private final PaymentRepository payments = Mockito.mock(PaymentRepository.class);
    private final BookingRepository bookings = Mockito.mock(BookingRepository.class);
    private final BookingSeatRepository seats = Mockito.mock(BookingSeatRepository.class);
    private final TicketRepository tickets = Mockito.mock(TicketRepository.class);
    private final PointLedgerService points = Mockito.mock(PointLedgerService.class);
    private final EntityManager entityManager = Mockito.mock(EntityManager.class);
    private final VnpayCallbackService service = new VnpayCallbackService(properties(), signature, payments,
            bookings, seats, tickets, points, entityManager);
    private final Map<String, String> input = new HashMap<>();
    private Booking booking;
    private Payment payment;
    private BookingSeat seat;

    @BeforeEach
    void setUp() {
        booking = new Booking(); booking.setId(1L); booking.setStatus("PENDING_PAYMENT");
        booking.setExpiresAt(Instant.now().plusSeconds(300));
        payment = new Payment(); payment.setId(2L); payment.setBooking(booking); payment.setStatus("PENDING");
        payment.setMethod("VNPAY"); payment.setAmount(new BigDecimal("10000"));
        seat = new BookingSeat(); seat.setBooking(booking); seat.setStatus("HELD");
        input.put("vnp_TmnCode", "ABCD1234"); input.put("vnp_TxnRef", "CP123");
        input.put("vnp_Amount", "1000000"); input.put("vnp_ResponseCode", "00");
        input.put("vnp_TransactionStatus", "00"); input.put("vnp_TransactionNo", "12345");
        when(signature.verify(input)).thenReturn(true);
        when(payments.findByProviderReference("CP123")).thenReturn(Optional.of(payment));
        when(bookings.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        when(payments.findById(2L)).thenReturn(Optional.of(payment));
        when(seats.findByBookingIdOrderByIdAsc(1L)).thenReturn(List.of(seat));
    }

    @Test
    void successConfirmsBookingAndIssuesOneTicket() {
        assertEquals("00", service.ipn(input).RspCode());
        assertEquals("SUCCESS", payment.getStatus());
        assertEquals("PAID", booking.getStatus());
        assertEquals("CONFIRMED", seat.getStatus());
        verify(tickets).save(any());
        assertEquals("02", service.ipn(input).RspCode());
    }

    @Test
    void signedReturnConfirmsBookingAndLaterIpnDoesNotIssueAnotherTicket() {
        assertEquals("2", service.processReturn(input));
        assertEquals("SUCCESS", payment.getStatus());
        assertEquals("PAID", booking.getStatus());
        assertEquals("CONFIRMED", seat.getStatus());
        assertEquals("2", service.processReturn(input));
        assertEquals("02", service.ipn(input).RspCode());
        verify(tickets).save(any());
    }

    @Test
    void signedReturnAfterIpnDoesNotIssueAnotherTicket() {
        assertEquals("00", service.ipn(input).RspCode());
        assertEquals("2", service.processReturn(input));
        verify(tickets).save(any());
    }

    @Test
    void invalidReturnDoesNotChangePaymentOrIssueTicket() {
        when(signature.verify(input)).thenReturn(false);
        assertNull(service.processReturn(input));
        assertEquals("PENDING", payment.getStatus());
        verify(tickets, never()).save(any());
    }

    @Test
    void lateSignedReturnRequiresReconciliationWithoutIssuingTicket() {
        booking.setExpiresAt(Instant.now().minusSeconds(1));
        assertEquals("2", service.processReturn(input));
        assertEquals("SUCCESS", payment.getStatus());
        assertEquals("RECONCILIATION_REQUIRED", booking.getStatus());
        assertEquals("EXPIRED", seat.getStatus());
        verify(tickets, never()).save(any());
    }

    @Test
    void signedReturnWithMissingTransactionNumberDoesNotChangePayment() {
        input.remove("vnp_TransactionNo");
        assertNull(service.processReturn(input));
        assertEquals("PENDING", payment.getStatus());
        verify(tickets, never()).save(any());
    }

    @Test
    void signedCancelledReturnDoesNotIssueTicket() {
        input.put("vnp_ResponseCode", "24");
        input.put("vnp_TransactionStatus", "02");
        assertEquals("2", service.processReturn(input));
        assertEquals("CANCELLED", payment.getStatus());
        assertEquals("PENDING_PAYMENT", booking.getStatus());
        verify(tickets, never()).save(any());
    }

    @Test
    void lateSuccessRecordsMoneyButDoesNotIssueTicket() {
        booking.setExpiresAt(Instant.now().minusSeconds(1));
        assertEquals("00", service.ipn(input).RspCode());
        assertEquals("SUCCESS", payment.getStatus());
        assertEquals("RECONCILIATION_REQUIRED", booking.getStatus());
        assertEquals("EXPIRED", seat.getStatus());
        verify(tickets, never()).save(any());
    }

    @Test
    void secondPaidAttemptIsRecordedForReconciliation() {
        booking.setStatus("PAID");
        when(payments.existsByBookingIdAndStatus(1L, "SUCCESS")).thenReturn(true);
        assertEquals("00", service.ipn(input).RspCode());
        assertEquals("RECONCILIATION_REQUIRED", payment.getStatus());
        assertEquals("PAID", booking.getStatus());
        assertTrue(payment.getPaidAt() != null);
        verify(tickets, never()).save(any());
    }

    @Test
    void paidBookingCannotBeRewrittenByAnotherPaidCallback() {
        booking.setStatus("PAID");
        assertEquals("00", service.ipn(input).RspCode());
        assertEquals("RECONCILIATION_REQUIRED", payment.getStatus());
        assertEquals("PAID", booking.getStatus());
        verify(tickets, never()).save(any());
    }

    @Test
    void successAfterFailedCallbackIsRecordedForManualReconciliation() {
        payment.setStatus("FAILED");
        assertEquals("00", service.ipn(input).RspCode());
        assertEquals("RECONCILIATION_REQUIRED", payment.getStatus());
        assertEquals("RECONCILIATION_REQUIRED", booking.getStatus());
        assertEquals("EXPIRED", seat.getStatus());
        verify(tickets, never()).save(any());
    }

    @Test
    void rejectsInvalidSignatureMerchantAndAmountBeforeMutation() {
        when(signature.verify(input)).thenReturn(false);
        assertEquals("97", service.ipn(input).RspCode());
        when(signature.verify(input)).thenReturn(true);
        input.put("vnp_TmnCode", "OTHER123");
        assertEquals("97", service.ipn(input).RspCode());
        input.put("vnp_TmnCode", "ABCD1234");
        input.put("vnp_Amount", "999999");
        assertEquals("04", service.ipn(input).RspCode());
        assertEquals("PENDING", payment.getStatus());
        verify(tickets, never()).save(any());
    }

    private static VnpayProperties properties() {
        return new VnpayProperties(true, "ABCD1234", "unit-test-secret",
                URI.create("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html"),
                URI.create("https://sandbox.vnpayment.vn/merchant_webapi/api/transaction"),
                URI.create("http://localhost:8080/api/v1/payments/vnpay/return"),
                URI.create("http://localhost:5173/payment/result"), "2.1.0", "pay", "VND", "vn",
                "Asia/Ho_Chi_Minh");
    }
}

package com.cinema.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cinema.config.VnpayProperties;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.BookingSeatRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.TicketRepository;
import com.cinema.repository.UserRepository;
import com.cinema.service.staff.StaffSaleHistoryService;
import com.cinema.service.staff.StaffSalesReportService;
import java.net.URI;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * APPROVED 10/12/2026: an authenticated username with no employee profile
 * must fail with 403 EMPLOYEE_NOT_FOUND on the counter/report endpoints,
 * never fall through to the 500 handler. BookingService counter endpoints
 * already behaved this way; these tests pin the summary, history and
 * counter-VNPAY paths that previously returned 500 / 200-empty / 404.
 */
class StaffCounterMissingEmployeeTests {

    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-01-02T00:00:00Z");

    @Test
    void salesSummaryForMissingEmployeeIsForbidden() {
        UserRepository users = mock(UserRepository.class);
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());

        StaffSalesReportService summary = new StaffSalesReportService(
                mock(BookingRepository.class), users);

        assertForbidden(() -> summary.getMySalesSummary("ghost", FROM, TO));
    }

    @Test
    void salesHistoryForMissingEmployeeIsForbidden() {
        UserRepository users = mock(UserRepository.class);
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());

        StaffSaleHistoryService history = new StaffSaleHistoryService(
                mock(BookingRepository.class), mock(PaymentRepository.class), users);

        assertForbidden(() -> history.getMySaleHistory("ghost", FROM, TO));
    }

    @Test
    void counterVnpayForMissingEmployeeIsForbidden() {
        UserRepository users = mock(UserRepository.class);
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());

        VnpayPaymentService payments = new VnpayPaymentService(
                enabledProperties(),
                mock(VnpaySignatureService.class),
                mock(BookingRepository.class),
                mock(BookingSeatRepository.class),
                mock(PaymentRepository.class),
                mock(TicketRepository.class),
                users);

        assertForbidden(() -> payments.createCounter("ghost", 42L, "127.0.0.1"));
    }

    @Test
    void counterVnpayMissingEmployeeIsForbiddenEvenWhenVnpayIsDisabled() {
        UserRepository users = mock(UserRepository.class);
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());

        VnpayPaymentService payments = new VnpayPaymentService(
                disabledProperties(),
                mock(VnpaySignatureService.class),
                mock(BookingRepository.class),
                mock(BookingSeatRepository.class),
                mock(PaymentRepository.class),
                mock(TicketRepository.class),
                users);

        assertForbidden(() -> payments.createCounter("ghost", 42L, "127.0.0.1"));
    }

    private void assertForbidden(org.junit.jupiter.api.function.Executable call) {
        BusinessException error = assertThrows(BusinessException.class, call);
        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        assertEquals("EMPLOYEE_NOT_FOUND", error.getMessage());
    }

    private VnpayProperties enabledProperties() {
        return vnpayProperties(true);
    }

    private VnpayProperties disabledProperties() {
        return vnpayProperties(false);
    }

    private VnpayProperties vnpayProperties(boolean enabled) {
        return new VnpayProperties(
                enabled,
                "TEST1234",
                "vnpay-unit-test-secret-not-a-real-credential",
                URI.create("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html"),
                URI.create("https://sandbox.vnpayment.vn/merchant_webapi/api/transaction"),
                URI.create("http://localhost:8081/api/v1/payments/vnpay/return"),
                URI.create("http://localhost:5173/payment/result"),
                "2.1.0",
                "pay",
                "VND",
                "vn",
                "Asia/Ho_Chi_Minh");
    }
}


package com.cinema.service.staff;

import com.cinema.dto.staff.StaffSaleHistoryResponse;
import com.cinema.entity.Booking;
import com.cinema.entity.Payment;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.PaymentRepository;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StaffSaleHistoryService {
    private static final Instant MIN_REPORT_DATE =
            Instant.parse("0001-01-01T00:00:00Z");

    private static final Instant MAX_REPORT_DATE =
            Instant.parse("9999-12-31T23:59:59.999999Z");

    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;

    public StaffSaleHistoryService(
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository
    ) {
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
    }

    public List<StaffSaleHistoryResponse> getMySaleHistory(
            String username,
            Instant fromDate,
            Instant toDate
    ) {
        // Kiểm tra khoảng thời gian
        if (fromDate != null && toDate != null
                && !fromDate.isBefore(toDate)) {
            throw new IllegalArgumentException(
                    "Ngày bắt đầu phải trước ngày kết thúc"
            );
        }
        // Tạo khoảng thời gian mặc định nếu người dùng không chọn ngày
        Instant effectiveFromDate = fromDate != null
                ? fromDate
                : MIN_REPORT_DATE;

        Instant effectiveToDate = toDate != null
                ? toDate
                : MAX_REPORT_DATE;

        // Lấy danh sách đơn hàng của nhân viên
        List<Booking> bookings =
                bookingRepository.findPaidCounterSalesHistory(
                        username,
                        effectiveFromDate,
                        effectiveToDate
                );

        // Chuyển từng Booking thành DTO
        return bookings.stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    private StaffSaleHistoryResponse toHistoryResponse(Booking booking) {

        // Lấy lần thanh toán thành công mới nhất
        Payment payment = paymentRepository
                .findFirstByBookingIdAndStatusOrderByCreatedAtDesc(
                        booking.getId(),
                        "SUCCESS"
                )
                .orElse(null);

        return new StaffSaleHistoryResponse(
                booking.getId(),
                booking.getBookingCode(),
                booking.getStatus(),
                booking.getShowtime().getMovie().getTitle(),
                booking.getShowtime().getRoom().getName(),
                booking.getShowtime().getStartsAt(),
                booking.getCreatedByUser() != null
                        ? booking.getCreatedByUser().getFullName()
                        : null,
                booking.getConfirmedByUser() != null
                        ? booking.getConfirmedByUser().getFullName()
                        : null,
                booking.getCreatedAt(),
                booking.getConfirmedAt(),
                payment != null ? payment.getMethod() : null,
                payment != null ? payment.getStatus() : null,
                booking.getTotalAmount()
        );
    }
}

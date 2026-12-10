
package com.cinema.service.staff;

import com.cinema.dto.staff.StaffSalesSummaryResponse;
import com.cinema.entity.User;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.UserRepository;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StaffSalesReportService {
    private static final Instant MIN_REPORT_DATE =
            Instant.parse("0001-01-01T00:00:00Z");

    private static final Instant MAX_REPORT_DATE =
            Instant.parse("9999-12-31T23:59:59.999999Z");

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    public StaffSalesReportService(
            BookingRepository bookingRepository,
            UserRepository userRepository
    ) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    public StaffSalesSummaryResponse getMySalesSummary(
            String username,
            Instant fromDate,
            Instant toDate
    ) {
        // 1. Kiểm tra khoảng thời gian.
        // Dữ liệu sai phải trả 400 theo contract, không rơi vào handler 500.
        if (fromDate != null && toDate != null
                && !fromDate.isBefore(toDate)) {
            throw BusinessException.badRequest("INVALID_REPORT_DATE_RANGE");
        }
        // Tạo khoảng thời gian mặc định nếu người dùng không chọn ngày
        Instant effectiveFromDate = fromDate != null
                ? fromDate
                : MIN_REPORT_DATE;

        Instant effectiveToDate = toDate != null
                ? toDate
                : MAX_REPORT_DATE;

        // 2. Tìm nhân viên đang đăng nhập.
        // APPROVED 10/12/2026: thiếu hồ sơ nhân viên trả 403 EMPLOYEE_NOT_FOUND,
        // không để IllegalArgumentException rơi vào handler 500.
        User employee = userRepository.findByUsername(username)
                .orElseThrow(() ->
                        BusinessException.forbidden("EMPLOYEE_NOT_FOUND"));

        // 3. Thống kê đơn hàng do nhân viên tạo
        Long totalCreatedBookings =
                bookingRepository.countPaidCounterBookingsCreatedBy(
                        username, effectiveFromDate, effectiveToDate
                );

        BigDecimal createdRevenue =
                bookingRepository.sumPaidCounterRevenueCreatedBy(
                        username, effectiveFromDate, effectiveToDate
                );

        // 4. Thống kê đơn hàng nhân viên xác nhận thanh toán CASH
        Long totalConfirmedCashBookings =
                bookingRepository.countPaidCounterBookingsConfirmedBy(
                        username, effectiveFromDate, effectiveToDate
                );

        BigDecimal confirmedCashRevenue =
                bookingRepository.sumPaidCounterRevenueConfirmedBy(
                        username, effectiveFromDate, effectiveToDate
                );

        // 5. Trả dữ liệu về DTO
        return new StaffSalesSummaryResponse(
                employee.getId(),
                employee.getFullName(),
                employee.getUsername(),
                fromDate,
                toDate,
                totalCreatedBookings != null ? totalCreatedBookings : 0L,
                createdRevenue != null ? createdRevenue : BigDecimal.ZERO,
                totalConfirmedCashBookings != null
                        ? totalConfirmedCashBookings : 0L,
                confirmedCashRevenue != null
                        ? confirmedCashRevenue : BigDecimal.ZERO
        );
    }
}

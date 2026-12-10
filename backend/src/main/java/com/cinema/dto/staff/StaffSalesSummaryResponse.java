
package com.cinema.dto.staff;

import java.math.BigDecimal;
import java.time.Instant;

public record StaffSalesSummaryResponse(

        // Thông tin nhân viên.
        Long employeeId,
        String employeeName,
        String username,

        // Khoảng thời gian báo cáo.
        Instant fromDate,
        Instant toDate,

        // Báo cáo theo nhân viên tạo đơn.
        Long totalCreatedBookings,
        BigDecimal createdRevenue,

        // Báo cáo theo nhân viên xác nhận thanh toán CASH.
        Long totalConfirmedCashBookings,
        BigDecimal confirmedCashRevenue

) {
}

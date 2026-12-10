
package com.cinema.controller.staff;

import com.cinema.dto.staff.StaffSalesSummaryResponse;
import com.cinema.service.staff.StaffSalesReportService;

import java.time.Instant;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/sales-reports")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
public class StaffSalesReportController {

    private final StaffSalesReportService staffSalesReportService;

    public StaffSalesReportController(
            StaffSalesReportService staffSalesReportService
    ) {
        this.staffSalesReportService = staffSalesReportService;
    }

    @GetMapping("/summary")
    public StaffSalesSummaryResponse getMySalesSummary(
            Authentication authentication,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant fromDate,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant toDate
    ) {
        return staffSalesReportService.getMySalesSummary(
                authentication.getName(),
                fromDate,
                toDate
        );
    }
}

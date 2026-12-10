
package com.cinema.controller.staff;

import com.cinema.dto.staff.StaffSaleHistoryResponse;
import com.cinema.service.staff.StaffSaleHistoryService;

import java.time.Instant;
import java.util.List;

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
public class StaffSaleHistoryController {

    private final StaffSaleHistoryService staffSaleHistoryService;

    public StaffSaleHistoryController(
            StaffSaleHistoryService staffSaleHistoryService
    ) {
        this.staffSaleHistoryService = staffSaleHistoryService;
    }

    @GetMapping("/history")
    public List<StaffSaleHistoryResponse> getMySaleHistory(
            Authentication authentication,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant fromDate,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant toDate
    ) {
        return staffSaleHistoryService.getMySaleHistory(
                authentication.getName(),
                fromDate,
                toDate
        );
    }
}

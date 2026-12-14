package com.cinema.controller.staff;

import com.cinema.dto.staff.CheckInResponse;
import com.cinema.service.staff.StaffCheckInService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Check-in và in vé tại quầy.
 */
@RestController
@RequestMapping("/api/v1/staff/check-in")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
@Tag(name = "Check-in quầy vé", description = "Tra cứu mã đơn và in vé giấy tại quầy")
public class StaffCheckInController {

    private final StaffCheckInService checkInService;

    public StaffCheckInController(StaffCheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @GetMapping("/{bookingCode}")
    @Operation(summary = "Tra cứu đơn theo mã đơn để chuẩn bị check-in")
    public CheckInResponse lookup(
            Authentication authentication,
            @PathVariable String bookingCode) {
        return checkInService.lookup(authentication.getName(), bookingCode);
    }

    @PostMapping("/{bookingCode}/confirm")
    @Operation(summary = "Xác nhận check-in và trả bộ vé để in tại quầy")
    public CheckInResponse confirm(
            Authentication authentication,
            @PathVariable String bookingCode) {
        return checkInService.confirm(authentication.getName(), bookingCode);
    }
}


package com.cinema.controller;

import com.cinema.dto.booking.TicketResponse;
import com.cinema.service.TicketCheckInService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/ticket-checkins")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
public class StaffTicketCheckInController {

    private final TicketCheckInService checkInService;

    public StaffTicketCheckInController(
            TicketCheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @PostMapping("/{ticketCode}")
    public TicketResponse checkIn(
            @PathVariable String ticketCode) {

        return checkInService.checkIn(ticketCode);
    }
}

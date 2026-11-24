package com.cinema.dto.booking;

import java.time.Instant;

public record TicketResponse(Long id, String ticketCode, String seatLabel, String status, Instant issuedAt) {}

package com.cinema.dto.admin.room;

import com.cinema.entity.Seat;

public record AdminSeatResponse(Long id, String rowLabel, int seatNumber, String seatType, String status) {
    public static AdminSeatResponse from(Seat seat) {
        return new AdminSeatResponse(seat.getId(), seat.getRowLabel(), seat.getSeatNumber(),
                seat.getSeatType(), seat.getStatus());
    }
}

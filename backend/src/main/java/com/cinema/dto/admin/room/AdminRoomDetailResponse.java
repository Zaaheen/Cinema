package com.cinema.dto.admin.room;

import com.cinema.entity.Room;
import java.util.List;

public record AdminRoomDetailResponse(Long id, String name, String status, boolean layoutLocked,
        List<AdminSeatResponse> seats) {
    public static AdminRoomDetailResponse from(Room room, boolean layoutLocked, List<AdminSeatResponse> seats) {
        return new AdminRoomDetailResponse(room.getId(), room.getName(), room.getStatus(), layoutLocked, seats);
    }
}

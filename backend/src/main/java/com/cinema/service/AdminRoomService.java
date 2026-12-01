package com.cinema.service;

import com.cinema.dto.admin.room.AdminRoomDetailResponse;
import com.cinema.dto.admin.room.AdminRoomRequest;
import com.cinema.dto.admin.room.AdminSeatRequest;
import com.cinema.dto.admin.room.AdminSeatResponse;
import com.cinema.entity.Room;
import com.cinema.entity.Seat;
import com.cinema.exception.BusinessException;
import com.cinema.repository.RoomRepository;
import com.cinema.repository.SeatRepository;
import com.cinema.repository.ShowtimeRepository;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@PreAuthorize("hasRole('ADMIN')")
public class AdminRoomService {
    private final RoomRepository rooms;
    private final SeatRepository seats;
    private final ShowtimeRepository showtimes;

    public AdminRoomService(RoomRepository rooms, SeatRepository seats, ShowtimeRepository showtimes) {
        this.rooms = rooms;
        this.seats = seats;
        this.showtimes = showtimes;
    }

    public AdminRoomDetailResponse create(AdminRoomRequest request) {
        Room room = new Room();
        room.setName(request.name().trim());
        room.setStatus(request.status());
        try {
            rooms.saveAndFlush(room);
        } catch (DataIntegrityViolationException exception) {
            throw BusinessException.conflict("ROOM_NAME_CONFLICT");
        }
        return AdminRoomDetailResponse.from(room, false, java.util.List.of());
    }

    @Transactional(readOnly = true)
    public AdminRoomDetailResponse get(Long roomId) {
        Room room = rooms.findById(roomId)
                .orElseThrow(() -> BusinessException.notFound("ROOM_NOT_FOUND"));
        return detail(room);
    }

    public AdminRoomDetailResponse update(Long roomId, AdminRoomRequest request) {
        Room room = lockedRoom(roomId);
        requireMutableLayout(roomId);
        room.setName(request.name().trim());
        room.setStatus(request.status());
        try {
            rooms.saveAndFlush(room);
        } catch (DataIntegrityViolationException exception) {
            throw BusinessException.conflict("ROOM_NAME_CONFLICT");
        }
        return detail(room);
    }

    public AdminSeatResponse addSeat(Long roomId, AdminSeatRequest request) {
        Room room = lockedRoom(roomId);
        requireMutableLayout(roomId);
        Seat seat = new Seat();
        seat.setRoom(room);
        apply(seat, request);
        return saveSeat(seat);
    }

    public AdminSeatResponse updateSeat(Long roomId, Long seatId, AdminSeatRequest request) {
        lockedRoom(roomId);
        requireMutableLayout(roomId);
        Seat seat = seats.findById(seatId)
                .filter(value -> value.getRoom().getId().equals(roomId))
                .orElseThrow(() -> BusinessException.notFound("SEAT_NOT_FOUND"));
        apply(seat, request);
        return saveSeat(seat);
    }

    private Room lockedRoom(Long roomId) {
        return rooms.findByIdForUpdate(roomId)
                .orElseThrow(() -> BusinessException.notFound("ROOM_NOT_FOUND"));
    }

    private void requireMutableLayout(Long roomId) {
        if (showtimes.existsByRoomId(roomId)) {
            throw BusinessException.conflict("ROOM_LAYOUT_LOCKED");
        }
    }

    private AdminRoomDetailResponse detail(Room room) {
        return AdminRoomDetailResponse.from(room, showtimes.existsByRoomId(room.getId()),
                seats.findByRoomIdOrderByRowLabelAscSeatNumberAsc(room.getId()).stream()
                        .map(AdminSeatResponse::from).toList());
    }

    private void apply(Seat seat, AdminSeatRequest request) {
        seat.setRowLabel(request.rowLabel().trim().toUpperCase(Locale.ROOT));
        seat.setSeatNumber(request.seatNumber());
        seat.setSeatType(request.seatType());
        seat.setStatus(request.status());
    }

    private AdminSeatResponse saveSeat(Seat seat) {
        try {
            return AdminSeatResponse.from(seats.saveAndFlush(seat));
        } catch (DataIntegrityViolationException exception) {
            throw BusinessException.conflict("SEAT_POSITION_CONFLICT");
        }
    }
}

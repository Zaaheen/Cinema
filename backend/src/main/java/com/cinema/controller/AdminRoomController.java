package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.dto.admin.room.AdminRoomDetailResponse;
import com.cinema.dto.admin.room.AdminRoomRequest;
import com.cinema.dto.admin.room.AdminSeatRequest;
import com.cinema.dto.admin.room.AdminSeatResponse;
import com.cinema.dto.admin.showtime.AdminRoomResponse;
import com.cinema.service.AdminRoomService;
import com.cinema.service.AdminShowtimeService;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/rooms")
public class AdminRoomController {
    private final AdminShowtimeService adminShowtimeService;
    private final AdminRoomService adminRoomService;

    public AdminRoomController(AdminShowtimeService adminShowtimeService, AdminRoomService adminRoomService) {
        this.adminShowtimeService = adminShowtimeService;
        this.adminRoomService = adminRoomService;
    }

    @GetMapping
    @Operation(summary = "Liệt kê phòng chiếu cho quản trị lịch chiếu")
    public ApiResponse<List<AdminRoomResponse>> list() {
        return ApiResponse.ok(adminShowtimeService.listRooms());
    }

    @PostMapping
    @Operation(summary = "Tạo phòng chiếu")
    public ResponseEntity<ApiResponse<AdminRoomDetailResponse>> create(@Valid @RequestBody AdminRoomRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(adminRoomService.create(request)));
    }

    @GetMapping("/{roomId}")
    @Operation(summary = "Xem phòng và sơ đồ ghế")
    public ApiResponse<AdminRoomDetailResponse> get(@PathVariable Long roomId) {
        return ApiResponse.ok(adminRoomService.get(roomId));
    }

    @PutMapping("/{roomId}")
    @Operation(summary = "Cập nhật phòng khi chưa có suất chiếu")
    public ApiResponse<AdminRoomDetailResponse> update(@PathVariable Long roomId,
            @Valid @RequestBody AdminRoomRequest request) {
        return ApiResponse.ok(adminRoomService.update(roomId, request));
    }

    @PostMapping("/{roomId}/seats")
    @Operation(summary = "Thêm ghế vào phòng khi chưa có suất chiếu")
    public ResponseEntity<ApiResponse<AdminSeatResponse>> addSeat(@PathVariable Long roomId,
            @Valid @RequestBody AdminSeatRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(adminRoomService.addSeat(roomId, request)));
    }

    @PutMapping("/{roomId}/seats/{seatId}")
    @Operation(summary = "Cập nhật vị trí, loại và trạng thái ghế khi chưa có suất chiếu")
    public ApiResponse<AdminSeatResponse> updateSeat(@PathVariable Long roomId, @PathVariable Long seatId,
            @Valid @RequestBody AdminSeatRequest request) {
        return ApiResponse.ok(adminRoomService.updateSeat(roomId, seatId, request));
    }
}

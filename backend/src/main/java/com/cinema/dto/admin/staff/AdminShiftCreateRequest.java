package com.cinema.dto.admin.staff;

import com.cinema.entity.ShiftType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

public record AdminShiftCreateRequest(
        @NotNull(message = "Vui lòng chọn nhân viên")
        Long employeeId,
        @NotNull(message = "Vui lòng chọn ngày làm việc")
        LocalDate workDate,
        @NotNull(message = "Vui lòng chọn ca làm")
        ShiftType shiftType,
        LocalTime startTime,
        LocalTime endTime,
        @Size(max = 255, message = "Ghi chú tối đa 255 ký tự")
        String note) {
}

package com.cinema.dto.booking;
import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;


public record CreateCounterSaleRequest(

        @NotNull
        @Positive
        Long showtimeId,

        @NotEmpty
        List<@NotNull @Positive Long> seatIds,

        // Số điện thoại hoặc email thành viên.
        // Để trống nếu khách mua vé không có tài khoản thành viên.
        String customerContact

) {
}
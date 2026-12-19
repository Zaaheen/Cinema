package com.cinema.config;

import jakarta.validation.constraints.AssertTrue;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Cửa sổ thời gian cho phép check-in/in vé tại quầy.
 *
 * <p>Mặc định cửa sổ mở 2 giờ trước và đóng 30 phút sau giờ bắt đầu suất chiếu.
 * Có thể ghi đè bằng biến môi trường mà không cần sửa code.</p>
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.check-in")
public class CheckInProperties {

    /** Cho phép check-in sớm nhất bao lâu trước giờ chiếu. */
    private Duration openBefore = Duration.ofHours(2);

    /** Cho phép check-in muộn nhất bao lâu sau giờ bắt đầu chiếu. */
    private Duration closeAfterStart = Duration.ofMinutes(30);

    @AssertTrue(message = "app.check-in.open-before và app.check-in.close-after-start không được âm")
    public boolean isWindowValid() {
        return (openBefore == null || !openBefore.isNegative())
                && (closeAfterStart == null || !closeAfterStart.isNegative());
    }
}

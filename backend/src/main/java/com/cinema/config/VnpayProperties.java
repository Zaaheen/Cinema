package com.cinema.config;

import java.net.URI;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "vnpay")
public record VnpayProperties(
        boolean enabled,
        String tmnCode,
        String hashSecret,
        URI paymentUrl,
        URI apiUrl,
        URI returnUrl,
        URI frontendResultUrl,
        String version,
        String command,
        String currency,
        String locale,
        String timezone) {

    public VnpayProperties {
        if (enabled) {
            if (tmnCode == null || !tmnCode.matches("[A-Za-z0-9]{8}")) {
                throw new IllegalArgumentException("VNPAY_TMN_CODE phải có 8 ký tự chữ/số khi VNPAY_ENABLED=true");
            }
            if (hashSecret == null || hashSecret.isBlank()) {
                throw new IllegalArgumentException("VNPAY_HASH_SECRET là bắt buộc khi VNPAY_ENABLED=true");
            }
            requireSandbox(paymentUrl, "/paymentv2/vpcpay.html", "VNPAY_PAYMENT_URL");
            requireSandbox(apiUrl, "/merchant_webapi/api/transaction", "VNPAY_API_URL");
            requireWebUrl(returnUrl, "VNPAY_RETURN_URL");
            requireWebUrl(frontendResultUrl, "VNPAY_FRONTEND_RESULT_URL");
            if (!"2.1.0".equals(version) || !"pay".equals(command) || !"VND".equals(currency)
                    || !"vn".equals(locale) || !"Asia/Ho_Chi_Minh".equals(timezone)) {
                throw new IllegalArgumentException("Cấu hình VNPAY Sandbox PAY 2.1.0 không hợp lệ");
            }
            ZoneId.of(timezone);
        }
    }

    private static void requireSandbox(URI url, String path, String name) {
        if (url == null || !"https".equalsIgnoreCase(url.getScheme())
                || !"sandbox.vnpayment.vn".equalsIgnoreCase(url.getHost())
                || !path.equals(url.getPath()) || url.getRawQuery() != null || url.getRawFragment() != null) {
            throw new IllegalArgumentException(name + " phải trỏ đến endpoint VNPAY Sandbox chính thức");
        }
    }

    private static void requireWebUrl(URI url, String name) {
        if (url == null || !("http".equalsIgnoreCase(url.getScheme())
                || "https".equalsIgnoreCase(url.getScheme())) || url.getHost() == null
                || url.getRawUserInfo() != null || url.getRawFragment() != null) {
            throw new IllegalArgumentException(name + " phải là HTTP(S) URL hợp lệ");
        }
    }
}

package com.cinema.service;

import com.cinema.config.VnpayProperties;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class VnpaySignatureService {
    private final VnpayProperties properties;

    public VnpaySignatureService(VnpayProperties properties) {
        this.properties = properties;
    }

    public String buildPaymentUrl(Map<String, String> parameters) {
        requireEnabled();
        String query = canonicalQuery(parameters);
        if (query.isEmpty()) {
            throw new IllegalArgumentException("VNPAY payment parameters cannot be empty");
        }
        return properties.paymentUrl() + "?" + query + "&vnp_SecureHash=" + sign(parameters);
    }

    public String sign(Map<String, String> parameters) {
        requireEnabled();
        return signRaw(canonicalQuery(parameters));
    }

    public String signRaw(String data) {
        requireEnabled();
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(properties.hashSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            byte[] signature = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(signature);
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể ký dữ liệu VNPAY", ex);
        }
    }

    public boolean verify(Map<String, String> parameters) {
        requireEnabled();
        String supplied = parameters.get("vnp_SecureHash");
        if (supplied == null || !supplied.matches("(?i)[0-9a-f]{128}")) {
            return false;
        }
        try {
            byte[] actual = java.util.HexFormat.of().parseHex(supplied);
            byte[] expected = java.util.HexFormat.of().parseHex(sign(parameters));
            return MessageDigest.isEqual(actual, expected);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public boolean verifyRaw(String data, String supplied) {
        requireEnabled();
        if (supplied == null || !supplied.matches("(?i)[0-9a-f]{128}")) {
            return false;
        }
        return MessageDigest.isEqual(java.util.HexFormat.of().parseHex(supplied),
                java.util.HexFormat.of().parseHex(signRaw(data)));
    }

    public String canonicalQuery(Map<String, String> parameters) {
        if (parameters == null) {
            throw new IllegalArgumentException("VNPAY parameters are required");
        }
        Map<String, String> sorted = new TreeMap<>();
        parameters.forEach((key, value) -> {
            if (key == null || !key.matches("vnp_[A-Za-z0-9]+")) {
                throw new IllegalArgumentException("Invalid VNPAY parameter name");
            }
            if (!"vnp_SecureHash".equals(key) && !"vnp_SecureHashType".equals(key)
                    && value != null && !value.isEmpty()) {
                sorted.put(key, value);
            }
        });
        return sorted.entrySet().stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(java.util.stream.Collectors.joining("&"));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private void requireEnabled() {
        if (!properties.enabled()) {
            throw new IllegalStateException("VNPAY Sandbox chưa được bật");
        }
    }
}

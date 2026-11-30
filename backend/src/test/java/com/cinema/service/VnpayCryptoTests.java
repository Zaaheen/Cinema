package com.cinema.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cinema.config.VnpayProperties;
import java.math.BigDecimal;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VnpayCryptoTests {
    private static VnpayProperties properties(boolean enabled, String tmnCode, String secret) {
        return new VnpayProperties(enabled, tmnCode, secret,
                URI.create("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html"),
                URI.create("https://sandbox.vnpayment.vn/merchant_webapi/api/transaction"),
                URI.create("http://localhost:8080/api/v1/payments/vnpay/return"),
                URI.create("http://localhost:5173/payment/result"), "2.1.0", "pay", "VND", "vn",
                "Asia/Ho_Chi_Minh");
    }

    @Test
    void signsSortedEncodedParametersAndRejectsTampering() {
        VnpaySignatureService service = new VnpaySignatureService(properties(true, "ABCD1234", "unit-test-secret"));
        Map<String, String> values = new HashMap<>();
        values.put("vnp_TxnRef", "CP123");
        values.put("vnp_OrderInfo", "Cinema booking A 1");
        values.put("vnp_Amount", "1000000");
        values.put("vnp_BankCode", "");
        assertEquals("vnp_Amount=1000000&vnp_OrderInfo=Cinema+booking+A+1&vnp_TxnRef=CP123",
                service.canonicalQuery(values));
        String hash = service.sign(values);
        assertEquals(128, hash.length());
        assertEquals("1ab81938a7da33a4b8c56b0d42c0d2a1ac399e23de5d921bf015a8708e37727d"
                + "254607e201127e0afb0e1ecfc85ae6f40dda314b97079a084ad104263e0e3252", hash);
        String url = service.buildPaymentUrl(values);
        assertTrue(url.startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?vnp_Amount=1000000"));
        assertTrue(url.endsWith("&vnp_SecureHash=" + hash));
        assertFalse(url.contains("&&"));
        values.put("vnp_SecureHash", hash);
        assertTrue(service.verify(values));
        values.put("vnp_Amount", "1000100");
        assertFalse(service.verify(values));
        assertTrue(service.verifyRaw("querydr|CP123", service.signRaw("querydr|CP123")));
        assertFalse(service.verifyRaw("querydr|CP124", service.signRaw("querydr|CP123")));
        values.put("vnp_SecureHash", "invalid");
        assertFalse(service.verify(values));
    }

    @Test
    void rejectsInvalidConfigurationAndMoney() {
        assertThrows(IllegalArgumentException.class, () -> properties(true, "", "secret"));
        assertThrows(IllegalArgumentException.class, () -> properties(true, "ABCD1234", ""));
        assertFalse(properties(false, "", "").enabled());
        assertThrows(IllegalArgumentException.class, () -> new VnpayProperties(true, "ABCD1234", "secret",
                URI.create("https://evil.example/paymentv2/vpcpay.html"),
                URI.create("https://sandbox.vnpayment.vn/merchant_webapi/api/transaction"),
                URI.create("http://localhost:8080/return"), URI.create("http://localhost:5173/payment/result"),
                "2.1.0", "pay", "VND", "vn", "Asia/Ho_Chi_Minh"));
        assertEquals("1000000", VnpayAmount.encode(new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class, () -> VnpayAmount.encode(new BigDecimal("10000.01")));
        assertThrows(IllegalArgumentException.class, () -> VnpayAmount.encode(BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> VnpayAmount.encode(new BigDecimal("10000000000")));
    }
}

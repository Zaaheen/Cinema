package com.cinema.service;

import java.math.BigDecimal;

public final class VnpayAmount {
    private VnpayAmount() {}

    public static String encode(BigDecimal vnd) {
        if (vnd == null || vnd.signum() <= 0) {
            throw new IllegalArgumentException("VNPAY amount must be positive");
        }
        try {
            BigDecimal wholeDong = vnd.stripTrailingZeros().setScale(0);
            String minorUnits = wholeDong.movePointRight(2).toBigIntegerExact().toString();
            if (minorUnits.length() > 12) {
                throw new IllegalArgumentException("VNPAY amount exceeds 12 digits");
            }
            return minorUnits;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("VNPAY amount must be whole VND", ex);
        }
    }
}

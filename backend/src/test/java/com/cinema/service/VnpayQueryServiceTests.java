package com.cinema.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.cinema.config.VnpayProperties;
import com.cinema.entity.Payment;
import com.cinema.exception.BusinessException;
import java.math.BigDecimal;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VnpayQueryServiceTests {
    private final VnpayProperties properties = new VnpayProperties(true, "TEST1234", "local-unit-key",
            URI.create("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html"),
            URI.create("https://sandbox.vnpayment.vn/merchant_webapi/api/transaction"),
            URI.create("http://localhost:8081/api/v1/payments/vnpay/return"),
            URI.create("http://localhost:5173/payment/result"), "2.1.0", "pay", "VND", "vn",
            "Asia/Ho_Chi_Minh");
    private final VnpaySignatureService signature = new VnpaySignatureService(properties);
    private final VnpayQueryService service = new VnpayQueryService(properties, signature);

    @Test
    void acceptsOnlySignedMatchingQueryResults() {
        Payment payment = new Payment();
        payment.setMethod("VNPAY");
        payment.setProviderReference("CPLOCAL123");
        payment.setAmount(new BigDecimal("100000"));
        Map<String, String> response = validResponse();
        assertEquals("00", service.validateResponse(payment, response).transactionStatus());

        for (Map.Entry<String, String> tamper : Map.of(
                "vnp_TmnCode", "OTHER123",
                "vnp_TxnRef", "CPOTHER123",
                "vnp_Amount", "20000000",
                "vnp_Command", "refund",
                "vnp_TransactionStatus", "bogus").entrySet()) {
            Map<String, String> changed = new LinkedHashMap<>(response);
            changed.put(tamper.getKey(), tamper.getValue());
            assertThrows(BusinessException.class, () -> service.validateResponse(payment, changed));
        }
        Map<String, String> signedWrongAmount = new LinkedHashMap<>(response);
        signedWrongAmount.put("vnp_Amount", "20000000");
        signedWrongAmount.put("vnp_SecureHash", signResponse(signedWrongAmount));
        assertThrows(BusinessException.class, () -> service.validateResponse(payment, signedWrongAmount));
    }

    private Map<String, String> validResponse() {
        Map<String, String> response = new LinkedHashMap<>();
        response.put("vnp_ResponseId", "response-1");
        response.put("vnp_Command", "querydr");
        response.put("vnp_ResponseCode", "00");
        response.put("vnp_Message", "Success");
        response.put("vnp_TmnCode", "TEST1234");
        response.put("vnp_TxnRef", "CPLOCAL123");
        response.put("vnp_Amount", "10000000");
        response.put("vnp_BankCode", "NCB");
        response.put("vnp_PayDate", "20261124140000");
        response.put("vnp_TransactionNo", "123456789");
        response.put("vnp_TransactionType", "01");
        response.put("vnp_TransactionStatus", "00");
        response.put("vnp_OrderInfo", "Cinema booking QA");
        response.put("vnp_PromotionCode", "");
        response.put("vnp_PromotionAmount", "");
        response.put("vnp_SecureHash", signResponse(response));
        return response;
    }

    private String signResponse(Map<String, String> response) {
        return signature.signRaw(String.join("|", response.get("vnp_ResponseId"), response.get("vnp_Command"),
                response.get("vnp_ResponseCode"), response.get("vnp_Message"), response.get("vnp_TmnCode"),
                response.get("vnp_TxnRef"), response.get("vnp_Amount"), response.get("vnp_BankCode"),
                response.get("vnp_PayDate"), response.get("vnp_TransactionNo"),
                response.get("vnp_TransactionType"), response.get("vnp_TransactionStatus"),
                response.get("vnp_OrderInfo"), response.get("vnp_PromotionCode"),
                response.get("vnp_PromotionAmount")));
    }
}

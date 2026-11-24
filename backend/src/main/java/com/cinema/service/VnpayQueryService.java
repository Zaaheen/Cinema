package com.cinema.service;

import com.cinema.config.VnpayProperties;
import com.cinema.entity.Payment;
import com.cinema.exception.BusinessException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Read-only QUERYDR for explicit reconciliation. It never changes payment or booking state. */
@Service
public class VnpayQueryService {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final String REQUEST_FIELDS = "vnp_RequestId|vnp_Version|vnp_Command|vnp_TmnCode|vnp_TxnRef|"
            + "vnp_TransactionDate|vnp_CreateDate|vnp_IpAddr|vnp_OrderInfo";
    private static final String RESPONSE_FIELDS = "vnp_ResponseId|vnp_Command|vnp_ResponseCode|vnp_Message|"
            + "vnp_TmnCode|vnp_TxnRef|vnp_Amount|vnp_BankCode|vnp_PayDate|vnp_TransactionNo|"
            + "vnp_TransactionType|vnp_TransactionStatus|vnp_OrderInfo|vnp_PromotionCode|vnp_PromotionAmount";
    private final VnpayProperties properties;
    private final VnpaySignatureService signature;
    private final RestClient client;

    public VnpayQueryService(VnpayProperties properties, VnpaySignatureService signature) {
        this.properties = properties;
        this.signature = signature;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    public QueryResult query(Payment payment, String serverIp) {
        if (!properties.enabled() || payment == null || !"VNPAY".equals(payment.getMethod())) {
            throw BusinessException.serviceUnavailable("VNPAY_QUERY_NOT_AVAILABLE");
        }
        if (serverIp == null || !serverIp.matches("[0-9a-fA-F:.]{7,45}")) {
            throw new IllegalArgumentException("Server IP is invalid");
        }
        Map<String, String> request = new LinkedHashMap<>();
        request.put("vnp_RequestId", UUID.randomUUID().toString().replace("-", ""));
        request.put("vnp_Version", properties.version());
        request.put("vnp_Command", "querydr");
        request.put("vnp_TmnCode", properties.tmnCode());
        request.put("vnp_TxnRef", payment.getProviderReference());
        request.put("vnp_TransactionDate", DATE.format(payment.getCreatedAt()));
        request.put("vnp_CreateDate", DATE.format(Instant.now()));
        request.put("vnp_IpAddr", serverIp);
        request.put("vnp_OrderInfo", "Cinema booking " + payment.getBooking().getBookingCode());
        request.put("vnp_SecureHash", signature.signRaw(join(request, REQUEST_FIELDS)));
        Map<?, ?> response;
        try {
            response = client.post().uri(properties.apiUrl()).contentType(MediaType.APPLICATION_JSON)
                    .body(request).retrieve().body(Map.class);
        } catch (RestClientException ex) {
            throw BusinessException.serviceUnavailable("VNPAY_QUERY_UNAVAILABLE");
        }
        Map<String, String> values = new LinkedHashMap<>();
        if (response == null) {
            throw BusinessException.conflict("VNPAY_QUERY_INVALID_RESPONSE");
        }
        response.forEach((key, value) -> values.put(String.valueOf(key), value == null ? "" : String.valueOf(value)));
        return validateResponse(payment, values);
    }

    QueryResult validateResponse(Payment payment, Map<String, String> values) {
        if (!signature.verifyRaw(join(values, RESPONSE_FIELDS), values.get("vnp_SecureHash"))
                || !"querydr".equals(values.get("vnp_Command"))
                || !twoDigits(values.get("vnp_ResponseCode"))
                || !twoDigits(values.get("vnp_TransactionStatus"))
                || !properties.tmnCode().equals(values.get("vnp_TmnCode"))
                || !payment.getProviderReference().equals(values.get("vnp_TxnRef"))
                || !VnpayAmount.encode(payment.getAmount()).equals(values.get("vnp_Amount"))) {
            throw BusinessException.conflict("VNPAY_QUERY_INVALID_RESPONSE");
        }
        return new QueryResult(values.get("vnp_ResponseCode"), values.get("vnp_TransactionStatus"),
                values.get("vnp_TransactionNo"), values.get("vnp_PayDate"));
    }

    private static boolean twoDigits(String value) {
        return value != null && value.matches("[0-9]{2}");
    }

    static String join(Map<String, String> values, String names) {
        return java.util.Arrays.stream(names.split("\\|"))
                .map(name -> values.getOrDefault(name, ""))
                .reduce((a, b) -> a + "|" + b).orElse("");
    }

    public record QueryResult(String responseCode, String transactionStatus, String transactionNo, String payDate) {}
}

package com.gilasoftware.commerce.payment;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentClient {

    private final RestClient http;
    private final ObjectReader paymentJson;

    PaymentClient(JsonMapper json, @Value("${payment.base-url}") String baseUrl,
                  @Value("${payment.connect-timeout-ms}") long connectTimeout,
                  @Value("${payment.read-timeout-ms}") long readTimeout) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeout)).build());
        factory.setReadTimeout(Duration.ofMillis(readTimeout));
        paymentJson = json.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    public Outcome charge(long orderId, BigDecimal amount) {
        try {
            return http.post().uri("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                    .header("Idempotency-Key", Long.toString(orderId)).body(new PaymentRequest(orderId, amount))
                    .exchange((request, response) -> {
                        MediaType type = response.getHeaders().getContentType();
                        if (response.getStatusCode().value() != 200 || type == null
                                || !MediaType.APPLICATION_JSON.isCompatibleWith(type)) {
                            return Outcome.UNKNOWN;
                        }
                        return verify(paymentJson.readTree(response.getBody()), orderId, amount);
                    });
        } catch (RestClientException | JacksonException | IllegalArgumentException exception) {
            return Outcome.UNKNOWN;
        }
    }

    private static Outcome verify(JsonNode result, long orderId, BigDecimal amount) {
        if (result == null || !result.isObject()) {
            return Outcome.UNKNOWN;
        }
        JsonNode id = result.path("orderId");
        JsonNode value = result.path("amount");
        String paymentId = result.path("paymentId").asText("");
        String timestamp = result.path("processedAt").asText("");
        if (!id.isIntegralNumber() || !id.canConvertToLong() || id.longValue() != orderId
                || !value.isNumber() || value.decimalValue().compareTo(amount) != 0
                || value.decimalValue().scale() > 2 || !UUID.fromString(paymentId).toString().equalsIgnoreCase(paymentId)
                || !isUtc(timestamp)) {
            return Outcome.UNKNOWN;
        }
        return switch (result.path("status").asText("")) {
            case "APPROVED" -> Outcome.APPROVED;
            case "DECLINED" -> Outcome.DECLINED;
            default -> Outcome.UNKNOWN;
        };
    }

    private static boolean isUtc(String timestamp) {
        try {
            return OffsetDateTime.parse(timestamp).getOffset().getTotalSeconds() == 0;
        } catch (DateTimeParseException exception) {
            return false;
        }
    }

    public enum Outcome {
        APPROVED, DECLINED, UNKNOWN
    }

    record PaymentRequest(long orderId, BigDecimal amount) {
    }

}

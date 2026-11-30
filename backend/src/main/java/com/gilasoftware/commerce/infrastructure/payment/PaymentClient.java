package com.gilasoftware.commerce.infrastructure.payment;

import com.gilasoftware.commerce.application.port.PaymentGateway;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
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
class PaymentClient implements PaymentGateway {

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

    @Override
    public Optional<Reply> requestPayment(long orderId, BigDecimal amount) {
        try {
            return http.post().uri("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                    .header("Idempotency-Key", Long.toString(orderId)).body(new PaymentRequest(orderId, amount))
                    .exchange((request, response) -> {
                        MediaType type = response.getHeaders().getContentType();
                        if (response.getStatusCode().value() != 200 || type == null
                                || !MediaType.APPLICATION_JSON.isCompatibleWith(type)) {
                            return Optional.empty();
                        }
                        return decode(paymentJson.readTree(response.getBody()));
                    });
        } catch (RestClientException | JacksonException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    private static Optional<Reply> decode(JsonNode result) {
        if (result == null || !result.isObject()) {
            return Optional.empty();
        }
        JsonNode id = result.path("orderId");
        JsonNode value = result.path("amount");
        if (!id.isIntegralNumber() || !id.canConvertToLong() || !value.isNumber()) {
            return Optional.empty();
        }
        return Optional.of(new Reply(id.longValue(), value.decimalValue(),
                result.path("paymentId").asText(""), result.path("processedAt").asText(""),
                result.path("status").asText("")));
    }

    record PaymentRequest(long orderId, BigDecimal amount) {
    }

}

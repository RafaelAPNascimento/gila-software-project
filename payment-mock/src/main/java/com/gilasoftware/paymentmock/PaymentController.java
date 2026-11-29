package com.gilasoftware.paymentmock;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
class PaymentController {

    private final Mode mode;
    private final long delay;
    private final Map<Long, Result> results = new ConcurrentHashMap<>();

    PaymentController(@Value("${payment.mode}") Mode mode, @Value("${payment.delay-ms}") long delay) {
        if (delay < 0) {
            throw new IllegalArgumentException("PAYMENT_DELAY_MS must be nonnegative");
        }
        this.mode = mode;
        this.delay = delay;
    }

    @PostMapping(path = "/api/v1/payments", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    Result pay(@RequestHeader(name = "Idempotency-Key", required = false) String key,
               @RequestBody JsonNode request) throws InterruptedException {
        JsonNode order = request.path("orderId");
        JsonNode value = request.path("amount");
        if (!order.isIntegralNumber() || !order.canConvertToLong() || order.longValue() <= 0
                || !Long.toString(order.longValue()).equals(key)) {
            throw PaymentErrors.problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Provide a positive orderId and matching Idempotency-Key.", "orderId");
        }
        if (!value.isNumber() || value.decimalValue().signum() <= 0 || value.decimalValue().scale() > 2) {
            throw PaymentErrors.problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Amount must be positive with at most two fractional digits.", "amount");
        }
        if (mode == Mode.ERROR) {
            throw PaymentErrors.problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Payment is unavailable.", null);
        }
        long orderId = order.longValue();
        Result result = results.computeIfAbsent(orderId,
                id -> new Result(UUID.randomUUID(), id, value.decimalValue(), mode, Instant.now()));
        Thread.sleep(delay);
        return result;
    }

    enum Mode {
        APPROVED, DECLINED, ERROR
    }

    record Result(UUID paymentId, long orderId, BigDecimal amount, Mode status, Instant processedAt) {
    }
}

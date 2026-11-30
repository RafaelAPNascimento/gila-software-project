package com.gilasoftware.commerce.application.port;

import java.math.BigDecimal;
import java.util.Optional;

public interface PaymentGateway {

    Optional<Reply> requestPayment(long orderId, BigDecimal amount);

    record Reply(long orderId, BigDecimal amount, String paymentId, String processedAt, String status) {
    }
}

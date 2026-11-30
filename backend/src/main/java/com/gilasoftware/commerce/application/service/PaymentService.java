package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.port.PaymentGateway;
import com.gilasoftware.commerce.domain.model.PaymentOutcome;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

    private final PaymentGateway gateway;

    public PaymentService(PaymentGateway gateway) {
        this.gateway = gateway;
    }

    public PaymentOutcome charge(long orderId, BigDecimal amount) {
        return gateway.requestPayment(orderId, amount)
                .map(reply -> classify(reply, orderId, amount))
                .orElse(PaymentOutcome.UNKNOWN);
    }

    private static PaymentOutcome classify(PaymentGateway.Reply reply, long orderId, BigDecimal amount) {
        if (reply.orderId() != orderId || reply.amount().compareTo(amount) != 0
                || reply.amount().scale() > 2 || !validMetadata(reply)) {
            return PaymentOutcome.UNKNOWN;
        }
        return switch (reply.status()) {
            case "APPROVED" -> PaymentOutcome.APPROVED;
            case "DECLINED" -> PaymentOutcome.DECLINED;
            default -> PaymentOutcome.UNKNOWN;
        };
    }

    private static boolean validMetadata(PaymentGateway.Reply reply) {
        try {
            return UUID.fromString(reply.paymentId()).toString().equalsIgnoreCase(reply.paymentId())
                    && OffsetDateTime.parse(reply.processedAt()).getOffset().getTotalSeconds() == 0;
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            return false;
        }
    }
}

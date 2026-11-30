package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.application.model.CheckoutCommand;
import com.gilasoftware.commerce.domain.model.Order;
import com.gilasoftware.commerce.domain.model.OrderStatus;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class CheckoutService {

    private final OrderTransactions orders;
    private final PaymentService payments;

    CheckoutService(OrderTransactions orders, PaymentService payments) {
        this.orders = orders;
        this.payments = payments;
    }

    public Result checkout(UUID key, CheckoutCommand request) {
        if (request.items().stream().map(CheckoutCommand.Item::productId).distinct().count() != request.items().size()) {
            throw UseCaseException.checkoutValidation("items", "Each product may appear only once.");
        }
        Result prepared = orders.prepare(key, request);
        if (!prepared.created()) {
            return prepared;
        }
        Order order = prepared.order();
        return switch (payments.charge(order.id(), order.total())) {
            case APPROVED -> new Result(orders.finish(order.id(), OrderStatus.CONFIRMED), true);
            case DECLINED -> new Result(orders.finish(order.id(), OrderStatus.PAYMENT_FAILED), true);
            case UNKNOWN -> prepared;
        };
    }

    public record Result(Order order, boolean created) {
    }
}

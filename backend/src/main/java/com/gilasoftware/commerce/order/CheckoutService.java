package com.gilasoftware.commerce.order;

import com.gilasoftware.commerce.payment.PaymentClient;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
class CheckoutService {

    private final OrderTransactions orders;
    private final PaymentClient payments;

    CheckoutService(OrderTransactions orders, PaymentClient payments) {
        this.orders = orders;
        this.payments = payments;
    }

    Result checkout(UUID key, CheckoutRequest request) {
        Result prepared = orders.prepare(key, request);
        if (!prepared.created()) {
            return prepared;
        }
        OrderResponse order = prepared.order();
        return switch (payments.charge(order.id(), order.total())) {
            case APPROVED -> new Result(orders.finish(order.id(), OrderResponse.Status.CONFIRMED), true);
            case DECLINED -> new Result(orders.finish(order.id(), OrderResponse.Status.PAYMENT_FAILED), true);
            case UNKNOWN -> prepared;
        };
    }

    record Result(OrderResponse order, boolean created) {
    }
}

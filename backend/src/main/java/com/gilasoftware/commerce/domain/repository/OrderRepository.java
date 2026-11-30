package com.gilasoftware.commerce.domain.repository;

import com.gilasoftware.commerce.domain.model.Order;
import com.gilasoftware.commerce.domain.model.OrderStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {
    void lockIdempotencyKey(UUID key);

    Optional<Long> findIdByKey(UUID key);

    long insert(UUID customerId, UUID key, BigDecimal total, List<Order.Item> items);

    int transitionPending(long orderId, OrderStatus status);

    Order find(long id);
}

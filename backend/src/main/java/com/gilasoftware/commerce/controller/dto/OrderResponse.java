package com.gilasoftware.commerce.controller.dto;

import com.gilasoftware.commerce.domain.model.Order;
import com.gilasoftware.commerce.domain.model.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(long id, OrderStatus status, List<Item> items, BigDecimal total, Instant createdAt, Instant updatedAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.id(), order.status(), order.items().stream()
                .map(item -> new Item(item.productId(), item.name(), item.sku(), item.unitPrice(),
                        item.quantity(), item.subtotal())).toList(), order.total(), order.createdAt(), order.updatedAt());
    }

    record Item(long productId, String name, String sku, BigDecimal unitPrice, int quantity, BigDecimal subtotal) {
    }
}

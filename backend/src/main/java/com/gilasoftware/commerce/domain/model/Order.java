package com.gilasoftware.commerce.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record Order(long id, OrderStatus status, List<Item> items, BigDecimal total, Instant createdAt, Instant updatedAt) {
    public record Item(long productId, String name, String sku, BigDecimal unitPrice, int quantity, BigDecimal subtotal) {
    }
}

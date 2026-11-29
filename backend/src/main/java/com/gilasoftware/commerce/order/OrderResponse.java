package com.gilasoftware.commerce.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

record OrderResponse(long id, Status status, List<Item> items, BigDecimal total, Instant createdAt, Instant updatedAt) {
    enum Status {
        PENDING_PAYMENT, CONFIRMED, PAYMENT_FAILED
    }

    record Item(long productId, String name, String sku, BigDecimal unitPrice, int quantity, BigDecimal subtotal) {
    }
}

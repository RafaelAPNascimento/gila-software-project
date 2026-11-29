package com.gilasoftware.commerce.product;

import java.math.BigDecimal;
import java.time.Instant;

record ProductResponse(long id, String sku, String name, String description, String category,
                       BigDecimal price, int stock, BigDecimal weightKg, Instant createdAt, Instant updatedAt) {

    static ProductResponse from(Product product, int stock) {
        return new ProductResponse(product.id, product.sku, product.name, product.description, product.category,
                product.price, stock, product.weightKg, product.createdAt, product.updatedAt);
    }
}

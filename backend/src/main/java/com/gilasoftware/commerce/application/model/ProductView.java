package com.gilasoftware.commerce.application.model;

import com.gilasoftware.commerce.domain.model.Product;
import java.math.BigDecimal;
import java.time.Instant;

public record ProductView(long id, String sku, String name, String description, String category,
                       BigDecimal price, int stock, BigDecimal weightKg, Instant createdAt, Instant updatedAt) {

    public static ProductView from(Product product, int stock) {
        return new ProductView(product.id(), product.sku(), product.name(), product.description(), product.category(),
                product.price(), stock, product.weightKg(), product.createdAt(), product.updatedAt());
    }
}

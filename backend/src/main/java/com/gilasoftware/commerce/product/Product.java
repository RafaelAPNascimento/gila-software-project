package com.gilasoftware.commerce.product;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String sku;
    String name;
    String description;
    String category;
    BigDecimal price;
    BigDecimal weightKg;
    Instant createdAt;
    Instant updatedAt;
    Instant deletedAt;

    protected Product() {
    }

    Product(String sku, CatalogDetails details, Instant now) {
        this.sku = sku;
        this.createdAt = now;
        replace(details, now);
    }

    void replace(CatalogDetails details, Instant now) {
        name = details.name();
        description = details.description();
        category = details.category();
        price = details.price();
        weightKg = details.weightKg();
        updatedAt = now;
    }

    void delete(Instant now) {
        if (deletedAt == null) {
            deletedAt = now;
            updatedAt = now;
        }
    }
}

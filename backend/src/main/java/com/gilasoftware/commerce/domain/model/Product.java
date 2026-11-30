package com.gilasoftware.commerce.domain.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;

@Entity
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String sku;
    private String name;
    private String description;
    private String category;
    private BigDecimal price;
    private BigDecimal weightKg;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant deletedAt;

    protected Product() {
    }

    public long id() {
        return id;
    }

    public String sku() {
        return sku;
    }

    public String name() {
        return name;
    }

    public String description() {
        return description;
    }

    public String category() {
        return category;
    }

    public BigDecimal price() {
        return price;
    }

    public BigDecimal weightKg() {
        return weightKg;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public static String normalizeSku(String sku) {
        return sku.strip().toUpperCase(Locale.ROOT);
    }

    public void replace(CatalogDetails details, Instant now) {
        name = details.name();
        description = details.description();
        category = details.category();
        price = details.price();
        weightKg = details.weightKg();
        updatedAt = now;
    }

    public void delete(Instant now) {
        if (deletedAt == null) {
            deletedAt = now;
            updatedAt = now;
        }
    }
}

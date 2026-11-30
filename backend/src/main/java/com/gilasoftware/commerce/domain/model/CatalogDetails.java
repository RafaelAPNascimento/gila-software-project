package com.gilasoftware.commerce.domain.model;

import java.math.BigDecimal;

public record CatalogDetails(String name, String description, String category, BigDecimal price, BigDecimal weightKg) {
}

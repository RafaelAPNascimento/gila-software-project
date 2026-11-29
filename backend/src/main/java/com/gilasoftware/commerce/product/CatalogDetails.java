package com.gilasoftware.commerce.product;

import java.math.BigDecimal;

record CatalogDetails(String name, String description, String category, BigDecimal price, BigDecimal weightKg) {
}

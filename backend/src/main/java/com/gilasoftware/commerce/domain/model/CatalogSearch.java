package com.gilasoftware.commerce.domain.model;

import java.math.BigDecimal;

public record CatalogSearch(String search, String category, BigDecimal minPrice, BigDecimal maxPrice,
                     int limit, int offset, String sortBy, String sortDirection) {
}

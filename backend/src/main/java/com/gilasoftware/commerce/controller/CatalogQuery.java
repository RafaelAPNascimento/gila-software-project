package com.gilasoftware.commerce.controller;

import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.domain.model.CatalogSearch;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

final class CatalogQuery {

    private CatalogQuery() {
    }

    static CatalogSearch from(Map<String, String> parameters) {
        BigDecimal minPrice = price(parameters, "minPrice");
        BigDecimal maxPrice = price(parameters, "maxPrice");
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw UseCaseException.invalid("minPrice", "Must not exceed maxPrice");
        }

        return new CatalogSearch(text(parameters, "search", 255), text(parameters, "category", 100),
                minPrice, maxPrice, integer(parameters, "limit", 20, 1, 100),
                integer(parameters, "offset", 0, 0, Integer.MAX_VALUE),
                choice(parameters, "sortBy", "name", Set.of("name", "price", "createdAt")),
                choice(parameters, "sortDirection", "asc", Set.of("asc", "desc")));
    }

    private static String text(Map<String, String> parameters, String name, int maximumLength) {
        String value = parameters.get(name);
        if (value != null && value.codePointCount(0, value.length()) > maximumLength) {
            throw UseCaseException.invalid(name, "Must contain at most " + maximumLength + " characters");
        }
        return value;
    }

    private static BigDecimal price(Map<String, String> parameters, String name) {
        String value = parameters.get(name);
        if (value == null) {
            return null;
        }
        try {
            BigDecimal result = new BigDecimal(value);
            if (result.signum() >= 0 && result.scale() <= 2) {
                return result;
            }
        } catch (NumberFormatException exception) {
            throw invalidPrice(name);
        }
        throw invalidPrice(name);
    }

    private static UseCaseException invalidPrice(String name) {
        return UseCaseException.invalid(name, "Must be a nonnegative decimal with at most two fractional digits");
    }

    private static int integer(Map<String, String> parameters, String name, int defaultValue, int min, int max) {
        String value = parameters.get(name);
        if (value == null) {
            return defaultValue;
        }
        try {
            int result = Integer.parseInt(value);
            if (result >= min && result <= max) {
                return result;
            }
        } catch (NumberFormatException exception) {
            throw invalidInteger(name, min, max);
        }
        throw invalidInteger(name, min, max);
    }

    private static UseCaseException invalidInteger(String name, int min, int max) {
        return UseCaseException.invalid(name, "Must be an integer between " + min + " and " + max);
    }

    private static String choice(Map<String, String> parameters, String name, String defaultValue, Set<String> choices) {
        String value = parameters.getOrDefault(name, defaultValue);
        if (!choices.contains(value)) {
            throw UseCaseException.invalid(name, "Unsupported " + name + " value");
        }
        return value;
    }
}

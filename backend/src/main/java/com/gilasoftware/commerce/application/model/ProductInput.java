package com.gilasoftware.commerce.application.model;

import com.gilasoftware.commerce.domain.model.CatalogDetails;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ProductInput(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 100) String sku,
        @Size(max = 2000) String description,
        @NotBlank @Size(max = 100) String category,
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price,
        @NotNull @PositiveOrZero Integer stock,
        @NotNull @Positive @Digits(integer = 7, fraction = 3) BigDecimal weightKg) {

    public CatalogDetails details() {
        return new CatalogDetails(name, description, category, price, weightKg);
    }
}

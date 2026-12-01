package com.gilasoftware.commerce.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class ProductTest {

    private static final Instant CREATED = Instant.parse("2026-11-30T12:00:00Z");
    private static final Instant CHANGED = CREATED.plusSeconds(60);

    @Test
    @ResourceLock(Resources.LOCALE)
    void normalizesSkuIndependentlyOfTheDefaultLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(Product.normalizeSku("  item-42  ")).isEqualTo("ITEM-42");
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void replacingDetailsPreservesIdentitySkuAndCreationTime() {
        var product = new Product();
        ReflectionTestUtils.setField(product, "id", 7L);
        ReflectionTestUtils.setField(product, "sku", "DESK");
        ReflectionTestUtils.setField(product, "createdAt", CREATED);
        var details = new CatalogDetails("Edited desk", "Edited description", "Office",
                new BigDecimal("29.99"), new BigDecimal("2.5"));

        product.replace(details, CHANGED);

        assertThat(product.id()).isEqualTo(7);
        assertThat(product.sku()).isEqualTo("DESK");
        assertThat(product.createdAt()).isEqualTo(CREATED);
        assertThat(product.updatedAt()).isEqualTo(CHANGED);
        assertThat(new CatalogDetails(product.name(), product.description(), product.category(),
                product.price(), product.weightKg())).isEqualTo(details);
    }

    @Test
    void repeatedSoftDeletionPreservesTheFirstDeletionAndUpdateTimestamps() {
        var product = new Product();

        product.delete(CHANGED);
        product.delete(CHANGED.plusSeconds(60));

        assertThat(product.isDeleted()).isTrue();
        assertThat(product.updatedAt()).isEqualTo(CHANGED);
        assertThat(ReflectionTestUtils.getField(product, "deletedAt")).isEqualTo(CHANGED);
    }
}

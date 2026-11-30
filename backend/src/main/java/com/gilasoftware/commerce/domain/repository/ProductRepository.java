package com.gilasoftware.commerce.domain.repository;

import com.gilasoftware.commerce.domain.model.CatalogDetails;
import com.gilasoftware.commerce.domain.model.CatalogSearch;
import com.gilasoftware.commerce.domain.model.Product;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ProductRepository {
    Optional<Long> insert(String sku, CatalogDetails details, Instant now);

    Product find(long id);

    Product lockForUpdate(long id);

    Product lockForUpdate(String sku);

    Product lockForCheckout(long id);

    SearchResult search(CatalogSearch search);

    record SearchResult(List<Product> items, long total) {
    }
}

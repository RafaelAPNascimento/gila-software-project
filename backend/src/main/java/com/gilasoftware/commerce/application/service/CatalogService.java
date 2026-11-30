package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.application.model.ProductInput;
import com.gilasoftware.commerce.application.model.ProductPage;
import com.gilasoftware.commerce.application.model.ProductView;
import com.gilasoftware.commerce.domain.model.CatalogDetails;
import com.gilasoftware.commerce.domain.model.CatalogSearch;
import com.gilasoftware.commerce.domain.model.Product;
import com.gilasoftware.commerce.domain.model.ProductImportOutcome;
import com.gilasoftware.commerce.domain.repository.ProductRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private final ProductRepository products;
    private final InventoryService inventory;

    CatalogService(ProductRepository products, InventoryService inventory) {
        this.products = products;
        this.inventory = inventory;
    }

    @Transactional
    public ProductView create(ProductInput input) {
        String sku = Product.normalizeSku(input.sku());
        if (sku.length() > 100) {
            throw UseCaseException.invalid("sku", "Normalized SKU must be at most 100 characters");
        }

        long id = insertProduct(sku, input).orElseThrow(() ->
                UseCaseException.skuAlreadyExists());
        return ProductView.from(products.find(id), input.stock());
    }

    @Transactional
    public ProductImportOutcome importProduct(ProductInput input) {
        String sku = Product.normalizeSku(input.sku());
        if (insertProduct(sku, input).isPresent()) {
            return ProductImportOutcome.CREATED;
        }

        Product product = products.lockForUpdate(sku);
        if (product.isDeleted()) {
            return ProductImportOutcome.PRODUCT_DELETED;
        }
        product.replace(input.details(), now());
        inventory.increaseStock(product.id(), input.stock());
        return ProductImportOutcome.UPDATED;
    }

    private Optional<Long> insertProduct(String sku, ProductInput input) {
        Optional<Long> id = products.insert(sku, input.details(), now());
        id.ifPresent(productId -> inventory.initializeStock(productId, input.stock()));
        return id;
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Optional<PurchasableProduct> lockForCheckout(long id) {
        Product product = products.lockForCheckout(id);
        if (product == null || product.isDeleted()) {
            return Optional.empty();
        }
        return Optional.of(new PurchasableProduct(product.name(), product.sku(), product.price()));
    }

    public record PurchasableProduct(String name, String sku, java.math.BigDecimal price) {
    }

    @Transactional(readOnly = true)
    public ProductView get(long id) {
        return response(active(products.find(id)));
    }

    @Transactional
    public ProductView replace(long id, CatalogDetails details) {
        Product product = active(products.lockForUpdate(id));
        product.replace(details, now());
        return response(product);
    }

    @Transactional
    public void delete(long id) {
        Product product = products.lockForUpdate(id);
        if (product == null) {
            throw UseCaseException.productNotFound();
        }
        product.delete(now());
    }

    @Transactional(readOnly = true)
    public ProductPage list(CatalogSearch search) {
        var result = products.search(search);
        List<Product> items = result.items();
        Map<Long, Integer> stock = inventory.availableStock(items.stream()
                .map(product -> product.id()).collect(Collectors.toSet()));
        return new ProductPage(items.stream().map(product -> ProductView.from(product, stock.get(product.id())))
                .toList(), result.total(), search.limit(), search.offset());
    }

    private ProductView response(Product product) {
        return ProductView.from(product, inventory.availableStock(Set.of(product.id())).get(product.id()));
    }

    private static Product active(Product product) {
        if (product == null || product.isDeleted()) {
            throw UseCaseException.productNotFound();
        }
        return product;
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}

package com.gilasoftware.commerce.product;

import com.gilasoftware.commerce.inventory.InventoryService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CatalogService {

    private final EntityManager products;
    private final InventoryService inventory;

    CatalogService(EntityManager products, InventoryService inventory) {
        this.products = products;
        this.inventory = inventory;
    }

    @Transactional
    public ProductResponse create(String sku, CatalogDetails details, int stock) {
        String normalizedSku = sku.strip().toUpperCase(Locale.ROOT);
        if (normalizedSku.length() > 100 || normalizedSku.isBlank()) {
            throw CatalogException.invalid("sku", "Normalized SKU must be nonblank and at most 100 characters");
        }

        Product product = new Product(normalizedSku, details, now());
        try {
            products.persist(product);
            products.flush();
        } catch (ConstraintViolationException exception) {
            if ("product_sku_key".equals(exception.getConstraintName())) {
                throw new CatalogException(409, "SKU_ALREADY_EXISTS", "The SKU is already reserved.");
            }
            throw exception;
        }
        inventory.initializeStock(product.id, stock);
        return ProductResponse.from(product, stock);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(long id) {
        return response(active(products.find(Product.class, id)));
    }

    @Transactional
    public ProductResponse replace(long id, CatalogDetails details) {
        Product product = active(products.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE));
        product.replace(details, now());
        return response(product);
    }

    @Transactional
    public void delete(long id) {
        Product product = products.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (product == null) {
            throw CatalogException.notFound();
        }
        product.delete(now());
    }

    @Transactional(readOnly = true)
    public ProductPage list(CatalogSearch search) {
        List<String> filters = new ArrayList<>(List.of("p.deletedAt is null"));
        Map<String, Object> values = new HashMap<>();
        if (search.search() != null && !search.search().isBlank()) {
            filters.add("""
                    (locate(lower(:search), lower(p.name)) > 0
                    or locate(lower(:search), lower(p.sku)) > 0
                    or locate(lower(:search), lower(p.category)) > 0)
                    """);
            values.put("search", search.search().strip());
        }
        if (search.category() != null) {
            filters.add("lower(p.category) = lower(:category)");
            values.put("category", search.category());
        }
        if (search.minPrice() != null) {
            filters.add("p.price >= :minPrice");
            values.put("minPrice", search.minPrice());
        }
        if (search.maxPrice() != null) {
            filters.add("p.price <= :maxPrice");
            values.put("maxPrice", search.maxPrice());
        }

        String where = " from Product p where " + String.join(" and ", filters);
        TypedQuery<Long> count = products.createQuery("select count(p)" + where, Long.class);
        TypedQuery<Product> page = products.createQuery("select p" + where
                + " order by p." + search.sortBy() + " " + search.sortDirection() + ", p.id asc", Product.class);
        values.forEach((name, value) -> {
            count.setParameter(name, value);
            page.setParameter(name, value);
        });

        long total = count.getSingleResult();
        List<Product> items = page.setFirstResult(search.offset()).setMaxResults(search.limit()).getResultList();
        Map<Long, Integer> stock = inventory.availableStock(items.stream()
                .map(product -> product.id).collect(Collectors.toSet()));
        return new ProductPage(items.stream().map(product -> ProductResponse.from(product, stock.get(product.id)))
                .toList(), total, search.limit(), search.offset());
    }

    private ProductResponse response(Product product) {
        return ProductResponse.from(product, inventory.availableStock(Set.of(product.id)).get(product.id));
    }

    private static Product active(Product product) {
        if (product == null || product.deletedAt != null) {
            throw CatalogException.notFound();
        }
        return product;
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}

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
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private final EntityManager products;
    private final InventoryService inventory;
    private final JdbcClient database;

    CatalogService(EntityManager products, InventoryService inventory, JdbcClient database) {
        this.products = products;
        this.inventory = inventory;
        this.database = database;
    }

    @Transactional
    public ProductResponse create(ProductInput input) {
        String sku = ProductInput.normalizeSku(input.sku());
        if (sku.length() > 100) {
            throw CatalogException.invalid("sku", "Normalized SKU must be at most 100 characters");
        }

        long id = insertProduct(sku, input).orElseThrow(() ->
                new CatalogException(409, "SKU_ALREADY_EXISTS", "The SKU is already reserved."));
        return ProductResponse.from(products.find(Product.class, id), input.stock());
    }

    @Transactional
    public ImportOutcome importProduct(ProductInput input) {
        String sku = ProductInput.normalizeSku(input.sku());
        if (insertProduct(sku, input).isPresent()) {
            return ImportOutcome.CREATED;
        }

        Product product = products.createQuery("select p from Product p where p.sku = :sku", Product.class)
                .setParameter("sku", sku).setLockMode(LockModeType.PESSIMISTIC_WRITE).getSingleResult();
        if (product.deletedAt != null) {
            return ImportOutcome.PRODUCT_DELETED;
        }
        product.replace(input.details(), now());
        inventory.increaseStock(product.id, input.stock());
        return ImportOutcome.UPDATED;
    }

    private Optional<Long> insertProduct(String sku, ProductInput input) {
        OffsetDateTime timestamp = now().atOffset(ZoneOffset.UTC);
        Optional<Long> id = database.sql("""
                INSERT INTO product (sku, name, description, category, price, weight_kg, created_at, updated_at)
                VALUES (:sku, :name, :description, :category, :price, :weightKg, :now, :now)
                ON CONFLICT (sku) DO NOTHING
                RETURNING id
                """).param("sku", sku).param("name", input.name()).param("description", input.description())
                .param("category", input.category()).param("price", input.price()).param("weightKg", input.weightKg())
                .param("now", timestamp).query(Long.class).optional();
        id.ifPresent(productId -> inventory.initializeStock(productId, input.stock()));
        return id;
    }

    public enum ImportOutcome {
        CREATED, UPDATED, PRODUCT_DELETED
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Optional<PurchasableProduct> lockForCheckout(long id) {
        Product product = products.find(Product.class, id, LockModeType.PESSIMISTIC_READ);
        if (product == null || product.deletedAt != null) {
            return Optional.empty();
        }
        return Optional.of(new PurchasableProduct(product.name, product.sku, product.price));
    }

    public record PurchasableProduct(String name, String sku, java.math.BigDecimal price) {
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

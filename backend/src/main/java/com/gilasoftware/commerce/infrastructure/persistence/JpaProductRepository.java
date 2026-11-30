package com.gilasoftware.commerce.infrastructure.persistence;

import com.gilasoftware.commerce.domain.model.CatalogDetails;
import com.gilasoftware.commerce.domain.model.CatalogSearch;
import com.gilasoftware.commerce.domain.model.Product;
import com.gilasoftware.commerce.domain.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JpaProductRepository implements ProductRepository {

    private final EntityManager products;
    private final JdbcClient database;

    JpaProductRepository(EntityManager products, JdbcClient database) {
        this.products = products;
        this.database = database;
    }

    @Override
    public Optional<Long> insert(String sku, CatalogDetails details, Instant now) {
        OffsetDateTime timestamp = now.atOffset(ZoneOffset.UTC);
        return database.sql("""
                INSERT INTO product (sku, name, description, category, price, weight_kg, created_at, updated_at)
                VALUES (:sku, :name, :description, :category, :price, :weightKg, :now, :now)
                ON CONFLICT (sku) DO NOTHING
                RETURNING id
                """).param("sku", sku).param("name", details.name()).param("description", details.description())
                .param("category", details.category()).param("price", details.price()).param("weightKg", details.weightKg())
                .param("now", timestamp).query(Long.class).optional();
    }

    @Override
    public Product find(long id) {
        return products.find(Product.class, id);
    }

    @Override
    public Product lockForUpdate(long id) {
        return products.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE);
    }

    @Override
    public Product lockForUpdate(String sku) {
        return products.createQuery("select p from Product p where p.sku = :sku", Product.class)
                .setParameter("sku", sku).setLockMode(LockModeType.PESSIMISTIC_WRITE).getSingleResult();
    }

    @Override
    public Product lockForCheckout(long id) {
        return products.find(Product.class, id, LockModeType.PESSIMISTIC_READ);
    }

    @Override
    public SearchResult search(CatalogSearch search) {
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
        return new SearchResult(items, total);
    }
}

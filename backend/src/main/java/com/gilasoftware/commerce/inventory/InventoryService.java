package com.gilasoftware.commerce.inventory;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final JdbcClient database;

    InventoryService(JdbcClient database) {
        this.database = database;
    }

    @Transactional
    public void initializeStock(long productId, int quantity) {
        requireNonnegative(quantity);
        database.sql("""
                INSERT INTO inventory (id, product_id, available_quantity, updated_at)
                VALUES (:id, :productId, :quantity, CURRENT_TIMESTAMP)
                """).param("id", UUID.randomUUID()).param("productId", productId)
                .param("quantity", quantity).update();
    }

    public Map<Long, Integer> availableStock(Set<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, Integer> stock = database.sql("""
                SELECT product_id, available_quantity FROM inventory WHERE product_id IN (:productIds)
                """).param("productIds", productIds)
                .query((row, index) -> Map.entry(row.getLong("product_id"), row.getInt("available_quantity")))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        if (stock.size() != productIds.size()) {
            throw new IllegalStateException("A product is missing inventory");
        }
        return stock;
    }

    @Transactional
    public boolean reserveStock(long productId, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Reservation quantity must be positive");
        }
        int updated = database.sql("""
                UPDATE inventory
                SET available_quantity = available_quantity - :quantity, updated_at = CURRENT_TIMESTAMP
                WHERE product_id = :productId AND available_quantity >= :quantity
                """).param("productId", productId).param("quantity", quantity).update();
        if (updated == 0) {
            availableStock(Set.of(productId));
        }
        return updated == 1;
    }

    @Transactional
    public void increaseStock(long productId, int quantity) {
        requireNonnegative(quantity);
        int updated = database.sql("""
                UPDATE inventory
                SET available_quantity = available_quantity + :quantity, updated_at = CURRENT_TIMESTAMP
                WHERE product_id = :productId
                """).param("productId", productId).param("quantity", quantity).update();
        if (updated != 1) {
            throw new IllegalStateException("A product is missing inventory");
        }
    }

    private static void requireNonnegative(int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("Stock quantity must be nonnegative");
        }
    }
}

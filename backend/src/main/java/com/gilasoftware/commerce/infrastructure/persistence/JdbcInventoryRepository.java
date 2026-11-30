package com.gilasoftware.commerce.infrastructure.persistence;

import com.gilasoftware.commerce.domain.repository.InventoryRepository;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcInventoryRepository implements InventoryRepository {

    private final JdbcClient database;

    JdbcInventoryRepository(JdbcClient database) {
        this.database = database;
    }

    @Override
    public void initializeStock(long productId, int quantity) {
        database.sql("""
                INSERT INTO inventory (id, product_id, available_quantity, updated_at)
                VALUES (:id, :productId, :quantity, CURRENT_TIMESTAMP)
                """).param("id", UUID.randomUUID()).param("productId", productId)
                .param("quantity", quantity).update();
    }

    @Override
    public Map<Long, Integer> availableStock(Set<Long> productIds) {
        return database.sql("""
                SELECT product_id, available_quantity FROM inventory WHERE product_id IN (:productIds)
                """).param("productIds", productIds)
                .query((row, index) -> Map.entry(row.getLong("product_id"), row.getInt("available_quantity")))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public int reserveStock(long productId, int quantity) {
        return database.sql("""
                UPDATE inventory
                SET available_quantity = available_quantity - :quantity, updated_at = CURRENT_TIMESTAMP
                WHERE product_id = :productId AND available_quantity >= :quantity
                """).param("productId", productId).param("quantity", quantity).update();
    }

    @Override
    public int increaseStock(long productId, int quantity) {
        return database.sql("""
                UPDATE inventory
                SET available_quantity = available_quantity + :quantity, updated_at = CURRENT_TIMESTAMP
                WHERE product_id = :productId
                """).param("productId", productId).param("quantity", quantity).update();
    }
}

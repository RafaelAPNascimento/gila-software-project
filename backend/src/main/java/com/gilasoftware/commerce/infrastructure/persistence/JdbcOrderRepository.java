package com.gilasoftware.commerce.infrastructure.persistence;

import com.gilasoftware.commerce.domain.model.Order;
import com.gilasoftware.commerce.domain.model.OrderStatus;
import com.gilasoftware.commerce.domain.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcOrderRepository implements OrderRepository {

    private final JdbcClient database;

    JdbcOrderRepository(JdbcClient database) {
        this.database = database;
    }

    @Override
    public void lockIdempotencyKey(UUID key) {
        database.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", key.toString()).query((row, index) -> Boolean.TRUE).single();
    }

    @Override
    public Optional<Long> findIdByKey(UUID key) {
        return database.sql("SELECT id FROM orders WHERE idempotency_key = :key")
                .param("key", key).query(Long.class).optional();
    }

    @Override
    public long insert(UUID customerId, UUID key, BigDecimal total, List<Order.Item> items) {
        long orderId = database.sql("""
                INSERT INTO orders (customer_id, status, total_amount, idempotency_key, created_at, updated_at)
                VALUES (:customer, 'PENDING_PAYMENT', :total, :key, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                RETURNING id
                """).param("customer", customerId).param("total", total).param("key", key).query(Long.class).single();
        for (var item : items) {
            database.sql("""
                    INSERT INTO order_item (id, order_id, product_id, product_name, product_sku, unit_price, quantity, subtotal)
                    VALUES (:id, :order, :product, :name, :sku, :price, :quantity, :subtotal)
                    """).param("id", UUID.randomUUID()).param("order", orderId).param("product", item.productId())
                    .param("name", item.name()).param("sku", item.sku()).param("price", item.unitPrice())
                    .param("quantity", item.quantity()).param("subtotal", item.subtotal()).update();
        }
        return orderId;
    }

    @Override
    public int transitionPending(long orderId, OrderStatus status) {
        return database.sql("""
                UPDATE orders SET status = :status, updated_at = CURRENT_TIMESTAMP
                WHERE id = :id AND status = 'PENDING_PAYMENT'
                """).param("status", status.name()).param("id", orderId).update();
    }

    @Override
    public Order find(long id) {
        List<Order.Item> items = database.sql("""
                SELECT product_id, product_name, product_sku, unit_price, quantity, subtotal
                FROM order_item WHERE order_id = :id ORDER BY product_id
                """).param("id", id).query((row, index) -> new Order.Item(row.getLong("product_id"),
                row.getString("product_name"), row.getString("product_sku"), row.getBigDecimal("unit_price"),
                row.getInt("quantity"), row.getBigDecimal("subtotal"))).list();
        return database.sql("SELECT status, total_amount, created_at, updated_at FROM orders WHERE id = :id")
                .param("id", id).query((row, index) -> new Order(id,
                        OrderStatus.valueOf(row.getString("status")), items, row.getBigDecimal("total_amount"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant(),
                        row.getObject("updated_at", OffsetDateTime.class).toInstant())).single();
    }
}

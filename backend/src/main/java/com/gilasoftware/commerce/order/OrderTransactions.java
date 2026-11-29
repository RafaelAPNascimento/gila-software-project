package com.gilasoftware.commerce.order;

import com.gilasoftware.commerce.customer.CustomerService;
import com.gilasoftware.commerce.inventory.InventoryService;
import com.gilasoftware.commerce.product.CatalogService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class OrderTransactions {

    private static final BigDecimal MAX_TOTAL = new BigDecimal("99999999999999999.99");
    private final JdbcClient database;
    private final CustomerService customers;
    private final CatalogService catalog;
    private final InventoryService inventory;

    OrderTransactions(JdbcClient database, CustomerService customers, CatalogService catalog, InventoryService inventory) {
        this.database = database;
        this.customers = customers;
        this.catalog = catalog;
        this.inventory = inventory;
    }

    @Transactional
    public CheckoutService.Result prepare(UUID key, CheckoutRequest request) {
        database.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", key.toString()).query((row, index) -> Boolean.TRUE).single();
        var existing = database.sql("SELECT id FROM orders WHERE idempotency_key = :key")
                .param("key", key).query(Long.class).optional();
        if (existing.isPresent()) {
            return new CheckoutService.Result(find(existing.get()), false);
        }

        UUID customerId = customers.findOrCreate(request.customer().name(), request.customer().email());
        var items = new ArrayList<OrderResponse.Item>();
        BigDecimal total = BigDecimal.ZERO;
        for (var item : request.items().stream().sorted(Comparator.comparing(CheckoutRequest.Item::productId)).toList()) {
            long id = item.productId();
            var product = catalog.lockForCheckout(id).orElseThrow(() -> CheckoutErrors.productNotFound(id));
            BigDecimal subtotal = product.price().multiply(BigDecimal.valueOf(item.quantity()));
            total = total.add(subtotal);
            if (total.compareTo(MAX_TOTAL) > 0) {
                throw CheckoutErrors.validation("items", "The order total exceeds the supported amount.");
            }
            items.add(new OrderResponse.Item(id, product.name(), product.sku(), product.price(), item.quantity(), subtotal));
        }

        for (var item : items) {
            if (!inventory.reserveStock(item.productId(), item.quantity())) {
                throw CheckoutErrors.insufficientStock(item.productId());
            }
        }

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
        return new CheckoutService.Result(find(orderId), true);
    }

    @Transactional
    public OrderResponse finish(long orderId, OrderResponse.Status status) {
        int transitioned = database.sql("""
                UPDATE orders SET status = :status, updated_at = CURRENT_TIMESTAMP
                WHERE id = :id AND status = 'PENDING_PAYMENT'
                """).param("status", status.name()).param("id", orderId).update();
        OrderResponse order = find(orderId);
        if (transitioned == 1 && status == OrderResponse.Status.PAYMENT_FAILED) {
            for (var item : order.items()) {
                inventory.increaseStock(item.productId(), item.quantity());
            }
        }
        return order;
    }

    private OrderResponse find(long id) {
        List<OrderResponse.Item> items = database.sql("""
                SELECT product_id, product_name, product_sku, unit_price, quantity, subtotal
                FROM order_item WHERE order_id = :id ORDER BY product_id
                """).param("id", id).query((row, index) -> new OrderResponse.Item(row.getLong("product_id"),
                row.getString("product_name"), row.getString("product_sku"), row.getBigDecimal("unit_price"),
                row.getInt("quantity"), row.getBigDecimal("subtotal"))).list();
        return database.sql("SELECT status, total_amount, created_at, updated_at FROM orders WHERE id = :id")
                .param("id", id).query((row, index) -> new OrderResponse(id,
                        OrderResponse.Status.valueOf(row.getString("status")), items, row.getBigDecimal("total_amount"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant(),
                        row.getObject("updated_at", OffsetDateTime.class).toInstant())).single();
    }
}

package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.application.model.CheckoutCommand;
import com.gilasoftware.commerce.domain.model.Order;
import com.gilasoftware.commerce.domain.model.OrderStatus;
import com.gilasoftware.commerce.domain.repository.OrderRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class OrderTransactions {

    private static final BigDecimal MAX_TOTAL = new BigDecimal("99999999999999999.99");
    private final OrderRepository database;
    private final CustomerService customers;
    private final CatalogService catalog;
    private final InventoryService inventory;

    OrderTransactions(OrderRepository database, CustomerService customers, CatalogService catalog, InventoryService inventory) {
        this.database = database;
        this.customers = customers;
        this.catalog = catalog;
        this.inventory = inventory;
    }

    @Transactional
    public CheckoutService.Result prepare(UUID key, CheckoutCommand request) {
        database.lockIdempotencyKey(key);
        var existing = database.findIdByKey(key);
        if (existing.isPresent()) {
            return new CheckoutService.Result(database.find(existing.get()), false);
        }

        UUID customerId = customers.findOrCreate(request.customer().name(), request.customer().email());
        var items = new ArrayList<Order.Item>();
        BigDecimal total = BigDecimal.ZERO;
        for (var item : request.items().stream().sorted(Comparator.comparing(CheckoutCommand.Item::productId)).toList()) {
            long id = item.productId();
            var product = catalog.lockForCheckout(id).orElseThrow(() -> UseCaseException.productNotFound(id));
            BigDecimal subtotal = product.price().multiply(BigDecimal.valueOf(item.quantity()));
            total = total.add(subtotal);
            if (total.compareTo(MAX_TOTAL) > 0) {
                throw UseCaseException.checkoutValidation("items", "The order total exceeds the supported amount.");
            }
            items.add(new Order.Item(id, product.name(), product.sku(), product.price(), item.quantity(), subtotal));
        }

        for (var item : items) {
            if (!inventory.reserveStock(item.productId(), item.quantity())) {
                throw UseCaseException.insufficientStock(item.productId());
            }
        }

        long orderId = database.insert(customerId, key, total, items);
        return new CheckoutService.Result(database.find(orderId), true);
    }

    @Transactional
    public Order finish(long orderId, OrderStatus status) {
        int transitioned = database.transitionPending(orderId, status);
        Order order = database.find(orderId);
        if (transitioned == 1 && status == OrderStatus.PAYMENT_FAILED) {
            for (var item : order.items()) {
                inventory.increaseStock(item.productId(), item.quantity());
            }
        }
        return order;
    }

}

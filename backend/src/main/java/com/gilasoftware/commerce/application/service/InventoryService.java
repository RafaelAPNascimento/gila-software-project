package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.domain.repository.InventoryRepository;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final InventoryRepository database;

    InventoryService(InventoryRepository database) {
        this.database = database;
    }

    @Transactional
    public void initializeStock(long productId, int quantity) {
        requireNonnegative(quantity);
        database.initializeStock(productId, quantity);
    }

    public Map<Long, Integer> availableStock(Set<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, Integer> stock = database.availableStock(productIds);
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
        int updated = database.reserveStock(productId, quantity);
        if (updated == 0) {
            availableStock(Set.of(productId));
        }
        return updated == 1;
    }

    @Transactional
    public void increaseStock(long productId, int quantity) {
        requireNonnegative(quantity);
        int updated = database.increaseStock(productId, quantity);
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

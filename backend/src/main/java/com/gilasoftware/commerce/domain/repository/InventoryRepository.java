package com.gilasoftware.commerce.domain.repository;

import java.util.Map;
import java.util.Set;

public interface InventoryRepository {
    void initializeStock(long productId, int quantity);

    Map<Long, Integer> availableStock(Set<Long> productIds);

    int reserveStock(long productId, int quantity);

    int increaseStock(long productId, int quantity);
}

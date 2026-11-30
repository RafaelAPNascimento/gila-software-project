package com.gilasoftware.commerce.application.model;

import java.util.List;

public record CheckoutCommand(Customer customer, List<Item> items) {

    public record Customer(String name, String email) {
    }

    public record Item(long productId, int quantity) {
    }
}

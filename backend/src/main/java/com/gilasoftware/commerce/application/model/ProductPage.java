package com.gilasoftware.commerce.application.model;

import java.util.List;

public record ProductPage(List<ProductView> items, long total, int limit, int offset) {
}

package com.gilasoftware.commerce.product;

import java.util.List;

record ProductPage(List<ProductResponse> items, long total, int limit, int offset) {
}

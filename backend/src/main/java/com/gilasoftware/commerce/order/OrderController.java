package com.gilasoftware.commerce.order;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
class OrderController {

    private final CheckoutService checkout;

    OrderController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    @PostMapping(path = "/api/v1/orders", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    ResponseEntity<OrderResponse> checkout(@RequestHeader(name = "Idempotency-Key", required = false) String header,
                                          @Valid @RequestBody CheckoutRequest request) {
        UUID key;
        try {
            key = UUID.fromString(header == null ? "" : header);
            if (!key.toString().equalsIgnoreCase(header)) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException exception) {
            throw CheckoutErrors.validation("Idempotency-Key", "A UUID idempotency key is required.");
        }
        if (request.items().stream().map(CheckoutRequest.Item::productId).distinct().count() != request.items().size()) {
            throw CheckoutErrors.validation("items", "Each product may appear only once.");
        }
        var result = checkout.checkout(key, request);
        return ResponseEntity.status(result.created() ? 201 : 200).body(result.order());
    }
}

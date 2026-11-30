package com.gilasoftware.commerce.controller;

import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.application.model.CheckoutCommand;
import com.gilasoftware.commerce.application.service.CheckoutService;
import com.gilasoftware.commerce.controller.dto.CheckoutRequest;
import com.gilasoftware.commerce.controller.dto.OrderResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
class OrdersController {

    private final CheckoutService checkout;

    OrdersController(CheckoutService checkout) {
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
            throw UseCaseException.checkoutValidation("Idempotency-Key", "A UUID idempotency key is required.");
        }
        var result = checkout.checkout(key, new CheckoutCommand(
                new CheckoutCommand.Customer(request.customer().name(), request.customer().email()),
                request.items().stream().map(item -> new CheckoutCommand.Item(item.productId(), item.quantity())).toList()));
        return ResponseEntity.status(result.created() ? 201 : 200).body(OrderResponse.from(result.order()));
    }
}

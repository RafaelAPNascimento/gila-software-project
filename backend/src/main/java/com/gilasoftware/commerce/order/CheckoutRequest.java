package com.gilasoftware.commerce.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;

record CheckoutRequest(@NotNull @Valid Customer customer,
                       @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid Item> items) {

    record Customer(@NotBlank @Size(max = 255) String name,
                    @NotBlank @Email @Size(max = 254) String email) {
        Customer {
            if (email != null) {
                email = email.strip().toLowerCase(Locale.ROOT);
            }
        }
    }

    record Item(@NotNull @Positive Long productId, @NotNull @Positive Integer quantity) {
    }
}

package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.domain.repository.CustomerRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class CustomerService {

    private final CustomerRepository database;

    CustomerService(CustomerRepository database) {
        this.database = database;
    }

    @Transactional
    public UUID findOrCreate(@NotBlank @Size(max = 255) String name, @NotBlank String email) {
        String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
        if (normalizedEmail.length() > 254) {
            throw new IllegalArgumentException("Email must be at most 254 characters");
        }
        return database.findOrCreate(name, normalizedEmail);
    }
}

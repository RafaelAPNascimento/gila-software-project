package com.gilasoftware.commerce.customer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class CustomerService {

    private final JdbcClient database;

    CustomerService(JdbcClient database) {
        this.database = database;
    }

    @Transactional
    public UUID findOrCreate(@NotBlank @Size(max = 255) String name, @NotBlank String email) {
        String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
        if (normalizedEmail.length() > 254) {
            throw new IllegalArgumentException("Email must be at most 254 characters");
        }
        return database.sql("""
                INSERT INTO customer (id, name, email, created_at, updated_at)
                VALUES (:id, :name, :email, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                ON CONFLICT (email) DO NOTHING
                RETURNING id
                """).param("id", UUID.randomUUID()).param("name", name).param("email", normalizedEmail)
                .query(UUID.class).optional().orElseGet(() -> database.sql("""
                        SELECT id FROM customer WHERE email = :email
                        """).param("email", normalizedEmail).query(UUID.class).single());
    }
}

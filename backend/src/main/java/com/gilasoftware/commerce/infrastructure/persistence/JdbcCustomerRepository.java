package com.gilasoftware.commerce.infrastructure.persistence;

import com.gilasoftware.commerce.domain.repository.CustomerRepository;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCustomerRepository implements CustomerRepository {

    private final JdbcClient database;

    JdbcCustomerRepository(JdbcClient database) {
        this.database = database;
    }

    @Override
    public UUID findOrCreate(String name, String normalizedEmail) {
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

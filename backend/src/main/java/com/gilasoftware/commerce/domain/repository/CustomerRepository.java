package com.gilasoftware.commerce.domain.repository;

import java.util.UUID;

public interface CustomerRepository {
    UUID findOrCreate(String name, String normalizedEmail);
}

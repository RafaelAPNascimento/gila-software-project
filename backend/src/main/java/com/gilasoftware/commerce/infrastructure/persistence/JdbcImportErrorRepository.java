package com.gilasoftware.commerce.infrastructure.persistence;

import com.gilasoftware.commerce.domain.model.ImportErrorType;
import com.gilasoftware.commerce.domain.repository.ImportErrorRepository;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcImportErrorRepository implements ImportErrorRepository {

    private final JdbcClient database;

    JdbcImportErrorRepository(JdbcClient database) {
        this.database = database;
    }

    @Override
    public void save(UUID importId, long rowNumber, String sku, ImportErrorType type, String message) {
        database.sql("""
                INSERT INTO import_error (id, import_id, row_number, sku, error_type, error_message, created_at)
                VALUES (:id, :importId, :rowNumber, :sku, :type, :message, CURRENT_TIMESTAMP)
                """).param("id", UUID.randomUUID()).param("importId", importId)
                .param("rowNumber", rowNumber).param("sku", sku.isBlank() ? null : sku.replace("\0", ""))
                .param("type", type.name()).param("message", message).update();
    }
}

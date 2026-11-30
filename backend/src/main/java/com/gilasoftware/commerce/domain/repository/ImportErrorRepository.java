package com.gilasoftware.commerce.domain.repository;

import com.gilasoftware.commerce.domain.model.ImportErrorType;
import java.util.UUID;

public interface ImportErrorRepository {

    void save(UUID importId, long rowNumber, String sku, ImportErrorType type, String message);
}

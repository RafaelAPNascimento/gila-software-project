package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.model.ProductInput;
import com.gilasoftware.commerce.application.port.CsvReader;
import com.gilasoftware.commerce.domain.model.ImportErrorType;
import com.gilasoftware.commerce.domain.model.Product;
import com.gilasoftware.commerce.domain.model.ProductImportOutcome;
import com.gilasoftware.commerce.domain.repository.ImportErrorRepository;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ProductImportService {

    private final CatalogService catalog;
    private final Validator validator;
    private final CsvReader csv;
    private final ImportErrorRepository errors;
    private final TransactionTemplate transaction;

    ProductImportService(CatalogService catalog, Validator validator, CsvReader csv, ImportErrorRepository errors,
            PlatformTransactionManager transactionManager) {
        this.catalog = catalog;
        this.validator = validator;
        this.csv = csv;
        this.errors = errors;
        transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Summary importCsv(byte[] bytes) {
        List<CsvReader.Row> records = csv.read(bytes);
        UUID importId = UUID.randomUUID();
        Set<String> seen = new HashSet<>();
        int created = 0;
        int updated = 0;
        int failed = 0;

        for (CsvReader.Row record : records) {
            String sku = Product.normalizeSku(record.sku());
            boolean duplicate = !sku.isBlank() && !seen.add(sku);
            if (duplicate) {
                saveError(importId, record, sku, ImportErrorType.DUPLICATE_SKU_IN_FILE, "The SKU already appeared in this file.");
            } else if (record.product() == null) {
                saveError(importId, record, sku, ImportErrorType.INVALID_COLUMN_COUNT, "Expected seven columns.");
            } else {
                ProductInput input = record.product();
                List<String> errors = validationErrors(input, sku);
                if (!errors.isEmpty()) {
                    saveError(importId, record, sku, ImportErrorType.VALIDATION_ERROR, String.join("; ", errors));
                } else {
                    ProductImportOutcome outcome;
                    try {
                        outcome = transaction.execute(status -> catalog.importProduct(input));
                    } catch (DataIntegrityViolationException exception) {
                        saveError(importId, record, sku, ImportErrorType.PERSISTENCE_ERROR, "The row could not be saved.");
                        failed++;
                        continue;
                    }
                    switch (outcome) {
                        case CREATED -> {
                            created++;
                            continue;
                        }
                        case UPDATED -> {
                            updated++;
                            continue;
                        }
                        case PRODUCT_DELETED -> saveError(importId, record, sku, ImportErrorType.PRODUCT_DELETED,
                                "The SKU belongs to a deleted product.");
                    }
                }
            }
            failed++;
        }
        return new Summary(importId, records.size(), created, updated, failed);
    }

    private List<String> validationErrors(ProductInput input, String normalizedSku) {
        List<String> errors = new ArrayList<>(validator.validate(input).stream()
                .map(issue -> issue.getPropertyPath() + " " + issue.getMessage()).sorted().toList());
        if (normalizedSku.length() > 100 && input.sku().length() <= 100) {
            errors.add("Normalized SKU must be at most 100 characters");
        }
        return errors;
    }

    private void saveError(UUID importId, CsvReader.Row record, String sku, ImportErrorType type, String message) {
        transaction.executeWithoutResult(status -> errors.save(importId, record.number(), sku, type, message));
    }

    public record Summary(UUID importId, int totalRecords, int created, int updated, int failed) {
    }
}

package com.gilasoftware.commerce.productimport;

import com.gilasoftware.commerce.product.CatalogService;
import com.gilasoftware.commerce.product.ProductInput;
import jakarta.validation.Validator;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.ErrorResponseException;

@Service
class ProductImportService {

    private static final Set<String> HEADERS = Set.of("name", "sku", "description", "category", "price", "stock", "weight_kg");
    private static final CSVFormat CSV = CSVFormat.RFC4180.builder().setIgnoreEmptyLines(true).get();
    private static final Pattern DECIMAL = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)");

    private final CatalogService catalog;
    private final Validator validator;
    private final JdbcClient database;
    private final TransactionTemplate transaction;

    ProductImportService(CatalogService catalog, Validator validator, JdbcClient database,
            PlatformTransactionManager transactionManager) {
        this.catalog = catalog;
        this.validator = validator;
        this.database = database;
        transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    Summary importCsv(byte[] bytes) {
        List<CSVRecord> records = parse(bytes);
        List<String> columns = records.getFirst().toList();
        UUID importId = UUID.randomUUID();
        Set<String> seen = new HashSet<>();
        int created = 0;
        int updated = 0;
        int failed = 0;

        for (CSVRecord record : records.subList(1, records.size())) {
            String sku = ProductInput.normalizeSku(value(record, columns, "sku"));
            boolean duplicate = !sku.isBlank() && !seen.add(sku);
            if (duplicate) {
                saveError(importId, record, sku, ErrorType.DUPLICATE_SKU_IN_FILE, "The SKU already appeared in this file.");
            } else if (record.size() != columns.size()) {
                saveError(importId, record, sku, ErrorType.INVALID_COLUMN_COUNT, "Expected seven columns.");
            } else {
                ProductInput input = input(record, columns);
                List<String> errors = validationErrors(input, sku);
                if (!errors.isEmpty()) {
                    saveError(importId, record, sku, ErrorType.VALIDATION_ERROR, String.join("; ", errors));
                } else {
                    CatalogService.ImportOutcome outcome;
                    try {
                        outcome = transaction.execute(status -> catalog.importProduct(input));
                    } catch (DataIntegrityViolationException exception) {
                        saveError(importId, record, sku, ErrorType.PERSISTENCE_ERROR, "The row could not be saved.");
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
                        case PRODUCT_DELETED -> saveError(importId, record, sku, ErrorType.PRODUCT_DELETED,
                                "The SKU belongs to a deleted product.");
                    }
                }
            }
            failed++;
        }
        return new Summary(importId, records.size() - 1, created, updated, failed);
    }

    private static List<CSVRecord> parse(byte[] bytes) {
        List<CSVRecord> records;
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            try (var parser = CSV.parse(new java.io.StringReader(text))) {
                records = parser.getRecords();
            }
        } catch (IOException | UncheckedIOException exception) {
            throw problem(400, "INVALID_CSV", "The file contains invalid UTF-8 or malformed CSV.");
        }
        if (records.size() < 2) {
            throw problem(400, "INVALID_CSV", "The CSV must have a header and at least one data record.");
        }
        List<String> headers = records.getFirst().toList();
        if (headers.size() != HEADERS.size() || !new HashSet<>(headers).equals(HEADERS)) {
            throw problem(400, "INVALID_CSV", "The CSV must contain each of the seven required headers exactly once.");
        }
        return records;
    }

    private static ProductInput input(CSVRecord row, List<String> columns) {
        String description = value(row, columns, "description");
        return new ProductInput(value(row, columns, "name"), value(row, columns, "sku"),
                description.isBlank() ? null : description, value(row, columns, "category"),
                decimal(value(row, columns, "price")), integer(value(row, columns, "stock")),
                decimal(value(row, columns, "weight_kg")));
    }

    private List<String> validationErrors(ProductInput input, String normalizedSku) {
        List<String> errors = new ArrayList<>(validator.validate(input).stream()
                .map(issue -> issue.getPropertyPath() + " " + issue.getMessage()).sorted().toList());
        if (normalizedSku.length() > 100 && input.sku().length() <= 100) {
            errors.add("Normalized SKU must be at most 100 characters");
        }
        return errors;
    }

    private static String value(CSVRecord record, List<String> columns, String column) {
        int index = columns.indexOf(column);
        return index < record.size() ? record.get(index) : "";
    }

    private static BigDecimal decimal(String input) {
        String value = input.strip();
        return DECIMAL.matcher(value).matches() ? new BigDecimal(value) : null;
    }

    private static Integer integer(String input) {
        try {
            return Integer.valueOf(input.strip());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void saveError(UUID importId, CSVRecord record, String sku, ErrorType type, String message) {
        transaction.executeWithoutResult(status -> database.sql("""
                INSERT INTO import_error (id, import_id, row_number, sku, error_type, error_message, created_at)
                VALUES (:id, :importId, :rowNumber, :sku, :type, :message, CURRENT_TIMESTAMP)
                """).param("id", UUID.randomUUID()).param("importId", importId)
                .param("rowNumber", record.getRecordNumber()).param("sku", sku.isBlank() ? null : sku.replace("\0", ""))
                .param("type", type.name()).param("message", message).update());
    }

    static ErrorResponseException problem(int status, String code, String detail) {
        HttpStatusCode httpStatus = HttpStatusCode.valueOf(status);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(httpStatus, detail);
        problem.setType(URI.create("about:blank"));
        problem.setProperty("code", code);
        return new ErrorResponseException(httpStatus, problem, null);
    }

    record Summary(UUID importId, int totalRecords, int created, int updated, int failed) {
    }

    private enum ErrorType {
        VALIDATION_ERROR, INVALID_COLUMN_COUNT, DUPLICATE_SKU_IN_FILE, PRODUCT_DELETED, PERSISTENCE_ERROR
    }
}

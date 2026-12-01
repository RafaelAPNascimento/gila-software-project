package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.model.ProductInput;
import com.gilasoftware.commerce.application.port.CsvReader;
import com.gilasoftware.commerce.domain.model.ImportErrorType;
import com.gilasoftware.commerce.domain.model.ProductImportOutcome;
import com.gilasoftware.commerce.domain.repository.ImportErrorRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductImportServiceTest {

    private final CatalogService catalog = mock(CatalogService.class);
    private final ImportErrorRepository errors = mock(ImportErrorRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);

    @Test
    void invalidFirstRowClaimsTheNormalizedSkuAndLaterRowsStillRun() {
        var invalid = product(" desk ", null);
        var duplicate = product("DESK", BigDecimal.TEN);
        var valid = product("CHAIR", BigDecimal.TEN);
        when(catalog.importProduct(valid)).thenReturn(ProductImportOutcome.CREATED);

        var summary = runImport(List.of(row(2, invalid), row(3, duplicate), row(4, valid)));

        assertThat(summary).isEqualTo(new ProductImportService.Summary(summary.importId(), 3, 1, 0, 2));
        verify(errors).save(eq(summary.importId()), eq(2L), eq("DESK"), eq(ImportErrorType.VALIDATION_ERROR),
                contains("price"));
        verify(errors).save(eq(summary.importId()), eq(3L), eq("DESK"), eq(ImportErrorType.DUPLICATE_SKU_IN_FILE),
                any(String.class));
        verify(catalog, never()).importProduct(invalid);
        verify(catalog, never()).importProduct(duplicate);
        verify(catalog).importProduct(valid);
    }

    @Test
    void rollsBackARecoverableRowBeforeLoggingItAndContinuesWithTheNextRow() {
        var failed = product("DESK", BigDecimal.TEN);
        var updated = product("CHAIR", BigDecimal.TEN);
        var failedTransaction = new SimpleTransactionStatus();
        var errorTransaction = new SimpleTransactionStatus();
        var updatedTransaction = new SimpleTransactionStatus();
        when(transactions.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(failedTransaction, errorTransaction, updatedTransaction);
        when(catalog.importProduct(failed)).thenThrow(new DataIntegrityViolationException("stock overflow"));
        when(catalog.importProduct(updated)).thenReturn(ProductImportOutcome.UPDATED);

        var summary = importRows(List.of(row(2, failed), row(3, updated)));

        assertThat(summary).isEqualTo(new ProductImportService.Summary(summary.importId(), 2, 0, 1, 1));
        var calls = inOrder(transactions, catalog, errors);
        calls.verify(transactions).getTransaction(any(TransactionDefinition.class));
        calls.verify(catalog).importProduct(failed);
        calls.verify(transactions).rollback(failedTransaction);
        calls.verify(transactions).getTransaction(any(TransactionDefinition.class));
        calls.verify(errors).save(eq(summary.importId()), eq(2L), eq("DESK"), eq(ImportErrorType.PERSISTENCE_ERROR),
                any(String.class));
        calls.verify(transactions).commit(errorTransaction);
        calls.verify(transactions).getTransaction(any(TransactionDefinition.class));
        calls.verify(catalog).importProduct(updated);
        calls.verify(transactions).commit(updatedTransaction);
    }

    private ProductImportService.Summary runImport(List<CsvReader.Row> rows) {
        when(transactions.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(call -> new SimpleTransactionStatus());
        return importRows(rows);
    }

    private ProductImportService.Summary importRows(List<CsvReader.Row> rows) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            return new ProductImportService(catalog, validator, bytes -> rows, errors, transactions)
                    .importCsv(new byte[0]);
        }
    }

    private static ProductInput product(String sku, BigDecimal price) {
        return new ProductInput("Office item", sku, null, "Office", price, 1, BigDecimal.ONE);
    }

    private static CsvReader.Row row(long number, ProductInput product) {
        return new CsvReader.Row(number, product.sku(), product);
    }
}

package com.gilasoftware.commerce;

import com.gilasoftware.commerce.application.service.CustomerService;
import com.gilasoftware.commerce.application.service.InventoryService;
import com.gilasoftware.commerce.application.service.PaymentService;
import com.gilasoftware.commerce.domain.model.PaymentOutcome;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CommerceIntegrationTest {

    private static final String PRODUCTS = "/api/v1/products";
    private static final String DETAILS = """
            {"name":"New Desk","category":"Office","price":29.99,"weightKg":1.25}
            """;

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-bookworm");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired MockMvc http;
    @Autowired JdbcClient database;
    @Autowired InventoryService inventory;
    @Autowired CustomerService customers;
    @Autowired TransactionTemplate transaction;
    @MockitoBean PaymentService payments;

    @BeforeEach
    void resetDatabase() {
        database.sql("TRUNCATE order_item, orders, import_error, inventory, product, customer RESTART IDENTITY").update();
    }

    @Test
    void createsReplacesAndSoftDeletesWithoutReleasingSkuOrInventory() throws Exception {
        http.perform(post(PRODUCTS).contentType(APPLICATION_JSON).content(product("Desk", " a-1 ", 5)))
                .andExpect(status().isCreated()).andExpect(header().string("Location", PRODUCTS + "/1"))
                .andExpect(jsonPath("$.sku").value("A-1")).andExpect(jsonPath("$.stock").value(5))
                .andExpect(jsonPath("$.description").value("Original"));
        http.perform(get(PRODUCTS + "/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(29.99));
        http.perform(put(PRODUCTS + "/1").contentType(APPLICATION_JSON).content(DETAILS))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("New Desk"))
                .andExpect(jsonPath("$.stock").value(5)).andExpect(jsonPath("$.description").value((Object) null));

        http.perform(delete(PRODUCTS + "/1")).andExpect(status().isNoContent());
        var deletedAt = database.sql("SELECT deleted_at FROM product WHERE id = 1").query(java.time.OffsetDateTime.class).single();
        http.perform(delete(PRODUCTS + "/1")).andExpect(status().isNoContent());
        assertThat(database.sql("SELECT deleted_at FROM product WHERE id = 1").query(java.time.OffsetDateTime.class).single())
                .isEqualTo(deletedAt);
        assertThat(inventory.availableStock(Set.of(1L))).containsEntry(1L, 5);
        http.perform(get(PRODUCTS + "/1")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        http.perform(post(PRODUCTS).contentType(APPLICATION_JSON).content(product("Duplicate", "a-1", 1)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SKU_ALREADY_EXISTS"));
    }

    @Test
    void searchesLiterallyAndKeepsPageOrderingAndTotals() throws Exception {
        create("Desk 100%_A", "A1", 0);
        create("Desk 100%_A", "A2", 2);
        create("Desk 100XXA", "B", 1);
        create("Desk 100%_A", "DELETED", 1);
        http.perform(delete(PRODUCTS + "/4")).andExpect(status().isNoContent());

        http.perform(get(PRODUCTS).param("search", "  %_a  ").param("category", "office")
                        .param("minPrice", "29.99").param("maxPrice", "29.99")
                        .param("sortBy", "price").param("sortDirection", "desc").param("limit", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(1))
                .andExpect(jsonPath("$.items[0].stock").value(0)).andExpect(jsonPath("$.total").value(2));
        http.perform(get(PRODUCTS).param("search", "%_a").param("offset", "9"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.offset").value(9));
    }

    @Test
    void rejectsInvalidRequestsWithProblemDetails() throws Exception {
        http.perform(get(PRODUCTS).param("sortBy", "sku"))
                .andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank")).andExpect(jsonPath("$.instance").value(PRODUCTS))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR")).andExpect(jsonPath("$.errors[0].field").value("sortBy"));
        http.perform(put(PRODUCTS + "/1").contentType(APPLICATION_JSON)
                        .content(DETAILS.replace("\"New Desk\"", "\"New Desk\",\"stock\":5")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.instance").value(PRODUCTS + "/1"));
        http.perform(post(PRODUCTS).contentType("text/plain").content("not JSON"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
        http.perform(post(PRODUCTS).contentType(APPLICATION_JSON)
                        .content(product("Desk", "A1", 1).replace("29.99", "29.999")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("price"));
        http.perform(post(PRODUCTS).contentType(APPLICATION_JSON)
                        .content(product("Desk", "A1", 1).replace("\"stock\":1", "\"stock\":1.9")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void stockUpdatesAreAtomicAndJoinCallerTransactions() throws Exception {
        create("Desk", "A1", 1);
        assertThat(race(() -> inventory.reserveStock(1, 1))).containsExactlyInAnyOrder(true, false);
        inventory.increaseStock(1, 2);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            inventory.reserveStock(1, 2);
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(inventory.availableStock(Set.of(1L))).containsEntry(1L, 2);
    }

    @Test
    void concurrentCustomerRequestsReuseNormalizedEmailAndRetainOriginalName() throws Exception {
        var ids = race(() -> customers.findOrCreate("Original", "  CUSTOMER@Example.com  "));
        assertThat(ids.getFirst()).isEqualTo(ids.getLast());
        assertThat(customers.findOrCreate("Changed", "customer@example.com")).isEqualTo(ids.getFirst());
        assertThat(database.sql("SELECT name FROM customer").query(String.class).single()).isEqualTo("Original");
    }

    @Test
    void importsTheSuppliedCsvAndAddsStockOnReupload() throws Exception {
        byte[] fixture = Files.readAllBytes(Path.of("../rules/Code Challenge E-Commerce.csv"));
        http.perform(multipart(PRODUCTS + "/import").file(csv(fixture)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalRecords").value(97))
                .andExpect(jsonPath("$.created").value(84)).andExpect(jsonPath("$.updated").value(0))
                .andExpect(jsonPath("$.failed").value(13));
        http.perform(multipart(PRODUCTS + "/import").file(csv(fixture)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.updated").value(84)).andExpect(jsonPath("$.failed").value(13));
        http.perform(get(PRODUCTS).param("search", "RS-001")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].stock").value(300));
        http.perform(get(PRODUCTS).param("search", "CB-010")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].description").value("Single origin, medium roast, 1kg bag"));
        assertThat(database.sql("SELECT count(*) FROM import_error").query(Long.class).single()).isEqualTo(26L);
    }

    @Test
    void rejectsMalformedCsvBeforeApplyingAnyRows() throws Exception {
        String malformed = "name,sku,description,category,price,stock,weight_kg\n"
                + "Desk,VALID,,Office,10,2,1\n"
                + "\"Unclosed,INVALID,,Office,10,1,1";
        http.perform(multipart(PRODUCTS + "/import").file(csv(malformed.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_CSV"))
                .andExpect(jsonPath("$.instance").value(PRODUCTS + "/import"));
        assertThat(database.sql("SELECT count(*) FROM product").query(Long.class).single()).isZero();
        assertThat(database.sql("SELECT count(*) FROM import_error").query(Long.class).single()).isZero();
    }

    @Test
    void recordsIndividualFailuresWithoutLosingOtherRows() throws Exception {
        create("Old", "DELETED", 1);
        http.perform(delete(PRODUCTS + "/1")).andExpect(status().isNoContent());
        create("Before overflow", "FULL", Integer.MAX_VALUE);
        String csv = """
                sku,name,description,category,price,stock,weight_kg
                id,Invalid first,,Office,free,2,1
                 ID ,Valid duplicate,,Office,10,2,1

                DELETED,Deleted,,Office,10,2,1
                FULL,Blocked edit,,Office,10,1,1
                OK,Success,,Office,10,2,1
                SHORT,Missing columns
                """;
        http.perform(multipart(PRODUCTS + "/import").file(csv(("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalRecords").value(6))
                .andExpect(jsonPath("$.created").value(1)).andExpect(jsonPath("$.failed").value(5));
        assertThat(database.sql("SELECT error_type FROM import_error ORDER BY row_number").query(String.class).list())
                .containsExactly("VALIDATION_ERROR", "DUPLICATE_SKU_IN_FILE", "PRODUCT_DELETED", "PERSISTENCE_ERROR",
                        "INVALID_COLUMN_COUNT");
        http.perform(get(PRODUCTS + "/2")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Before overflow"))
                .andExpect(jsonPath("$.stock").value(Integer.MAX_VALUE));
    }

    @Test
    void rejectsMissingUnsupportedAndOversizedUploads() throws Exception {
        http.perform(multipart(PRODUCTS + "/import")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CSV"));
        http.perform(multipart(PRODUCTS + "/import").file(
                        new MockMultipartFile("file", "document.pdf", "application/pdf", new byte[]{1})))
                .andExpect(status().isUnsupportedMediaType());
        http.perform(multipart(PRODUCTS + "/import").file(csv(new byte[5 * 1024 * 1024 + 1])))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value("UPLOAD_TOO_LARGE"));
    }

    @Test
    void confirmsWithCurrentPriceAndReplaysThePersistedSnapshot() throws Exception {
        create("Desk", "A1", 2);
        UUID key = UUID.randomUUID();
        when(payments.charge(anyLong(), any())).thenAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(database.sql("SELECT status FROM orders").query(String.class).single()).isEqualTo("PENDING_PAYMENT");
            assertThat(invocation.<BigDecimal>getArgument(1)).isEqualByComparingTo("59.98");
            return PaymentOutcome.APPROVED;
        });
        http.perform(order(key, "{\"productId\":1,\"quantity\":2}"))
                .andExpect(status().isCreated()).andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.total").value(59.98))
                .andExpect(jsonPath("$.items[0].name").value("Desk"))
                .andExpect(jsonPath("$.customer").doesNotExist());
        http.perform(put(PRODUCTS + "/1").contentType(APPLICATION_JSON).content(DETAILS.replace("29.99", "20.00")))
                .andExpect(status().isOk());
        http.perform(order(key, "{\"productId\":9,\"quantity\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(29.99));
        assertThat(inventory.availableStock(Set.of(1L))).containsEntry(1L, 0);
        verify(payments).charge(anyLong(), any());
    }

    @Test
    void declineRestoresStockExactlyOnceEvenAfterDeletion() throws Exception {
        create("Desk", "A1", 1);
        UUID key = UUID.randomUUID();
        String item = "{\"productId\":1,\"quantity\":1}";
        when(payments.charge(anyLong(), any())).thenAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            http.perform(delete(PRODUCTS + "/1")).andExpect(status().isNoContent());
            return PaymentOutcome.DECLINED;
        });
        http.perform(order(key, item)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAYMENT_FAILED"));
        http.perform(order(key, item)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAYMENT_FAILED"));
        assertThat(inventory.availableStock(Set.of(1L))).containsEntry(1L, 1);
        verify(payments).charge(anyLong(), any());
    }

    @Test
    void concurrentDuplicateKeyReturnsTheSamePendingOrderAndReservesOnce() throws Exception {
        create("Desk", "A1", 1);
        UUID key = UUID.randomUUID();
        String item = "{\"productId\":1,\"quantity\":1}";
        var charging = new CountDownLatch(1);
        var replayed = new CountDownLatch(1);
        when(payments.charge(anyLong(), any())).thenAnswer(invocation -> {
            charging.countDown();
            assertThat(replayed.await(10, TimeUnit.SECONDS)).isTrue();
            return PaymentOutcome.UNKNOWN;
        });
        try (var executor = Executors.newSingleThreadExecutor()) {
            var first = executor.submit(() -> http.perform(order(key, item)).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(1)).andExpect(jsonPath("$.status").value("PENDING_PAYMENT")));
            try {
                assertThat(charging.await(10, TimeUnit.SECONDS)).isTrue();
                http.perform(order(key, item)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(1)).andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
            } finally {
                replayed.countDown();
            }
            first.get(10, TimeUnit.SECONDS);
        }
        assertThat(inventory.availableStock(Set.of(1L))).containsEntry(1L, 0);
        verify(payments).charge(anyLong(), any());
    }

    @Test
    void onlyOneConcurrentBuyerGetsTheLastUnit() throws Exception {
        create("Desk", "A1", 1);
        when(payments.charge(anyLong(), any())).thenReturn(PaymentOutcome.APPROVED);
        var responses = race(() -> http.perform(order(UUID.randomUUID(), "{\"productId\":1,\"quantity\":1}"))
                .andReturn().getResponse().getStatus());
        assertThat(responses).containsExactlyInAnyOrder(201, 409);
        verify(payments).charge(anyLong(), any());
    }

    @Test
    void insufficientStockRollsBackOtherItemsAndSkipsPayment() throws Exception {
        create("Desk", "A1", 1);
        create("Chair", "A2", 0);
        UUID key = UUID.randomUUID();
        http.perform(order(key, "{\"productId\":2,\"quantity\":1},{\"productId\":1,\"quantity\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.productId").value(2));
        assertThat(inventory.availableStock(Set.of(1L))).containsEntry(1L, 1);
        assertThat(database.sql("SELECT count(*) FROM orders").query(Long.class).single()).isZero();
        verifyNoInteractions(payments);
    }

    @Test
    void rejectsDuplicateItemsAndUnexpectedCheckoutFields() throws Exception {
        http.perform(order(UUID.randomUUID(), "{\"productId\":1,\"quantity\":1},{\"productId\":1,\"quantity\":2}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("items"));
        http.perform(order(UUID.randomUUID(), "{\"productId\":1,\"quantity\":1,\"price\":1}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(payments);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder order(UUID key, String items) {
        return post("/api/v1/orders").header("Idempotency-Key", key).contentType(APPLICATION_JSON)
                .content("""
                        {"customer":{"name":"Buyer","email":" BUYER@example.com "},"items":[%s]}
                        """.formatted(items));
    }

    private static MockMultipartFile csv(byte[] bytes) {
        return new MockMultipartFile("file", "products.csv", "text/csv", bytes);
    }

    private void create(String name, String sku, int stock) throws Exception {
        http.perform(post(PRODUCTS).contentType(APPLICATION_JSON).content(product(name, sku, stock)))
                .andExpect(status().isCreated());
    }

    private static String product(String name, String sku, int stock) {
        return """
                {"name":"%s","sku":"%s","description":"Original","category":"Office","price":29.99,"stock":%d,"weightKg":1.25}
                """.formatted(name, sku, stock);
    }

    private static <T> List<T> race(Callable<T> operation) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<T> concurrentOperation = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for the race");
            }
            return operation.call();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(concurrentOperation);
            var second = executor.submit(concurrentOperation);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
    }
}

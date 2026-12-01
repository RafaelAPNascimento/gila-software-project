package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.exception.UseCaseError;
import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.application.model.CheckoutCommand;
import com.gilasoftware.commerce.domain.model.Order;
import com.gilasoftware.commerce.domain.model.OrderStatus;
import com.gilasoftware.commerce.domain.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderTransactionsTest {

    private static final UUID KEY = UUID.fromString("11a4c9c2-7140-4042-a217-349240013dcb");
    private static final UUID CUSTOMER_ID = UUID.fromString("e94c577a-68a2-40ba-8244-6b3793648bd1");
    private static final CheckoutCommand.Customer CUSTOMER = new CheckoutCommand.Customer("Buyer", "buyer@example.com");
    private static final CheckoutCommand REQUEST = new CheckoutCommand(CUSTOMER,
            List.of(new CheckoutCommand.Item(9, 1), new CheckoutCommand.Item(2, 2)));
    private static final List<Order.Item> ITEMS = List.of(
            new Order.Item(2, "Desk", "DESK", new BigDecimal("15.25"), 2, new BigDecimal("30.50")),
            new Order.Item(9, "Chair", "CHAIR", new BigDecimal("5.75"), 1, new BigDecimal("5.75")));
    private static final BigDecimal TOTAL = new BigDecimal("36.25");

    private final OrderRepository repository = mock(OrderRepository.class);
    private final CustomerService customers = mock(CustomerService.class);
    private final CatalogService catalog = mock(CatalogService.class);
    private final InventoryService inventory = mock(InventoryService.class);
    private final OrderTransactions orders = new OrderTransactions(repository, customers, catalog, inventory);

    @Test
    void claimsTheKeyBeforeLookupAndReturnsAnExistingOrderWithoutProcessingItems() {
        var existing = order(OrderStatus.CONFIRMED);
        when(repository.findIdByKey(KEY)).thenReturn(Optional.of(existing.id()));
        when(repository.find(existing.id())).thenReturn(existing);

        assertThat(orders.prepare(KEY, REQUEST)).isEqualTo(new CheckoutService.Result(existing, false));

        var calls = inOrder(repository);
        calls.verify(repository).lockIdempotencyKey(KEY);
        calls.verify(repository).findIdByKey(KEY);
        calls.verify(repository).find(existing.id());
        verifyNoInteractions(customers, catalog, inventory);
    }

    @Test
    void locksAndReservesInProductIdOrderAndPersistsCurrentPriceSnapshots() {
        var pending = order(OrderStatus.PENDING_PAYMENT);
        when(customers.findOrCreate(CUSTOMER.name(), CUSTOMER.email())).thenReturn(CUSTOMER_ID);
        for (var item : ITEMS) {
            when(catalog.lockForCheckout(item.productId())).thenReturn(Optional.of(
                    new CatalogService.PurchasableProduct(item.name(), item.sku(), item.unitPrice())));
            when(inventory.reserveStock(item.productId(), item.quantity())).thenReturn(true);
        }
        when(repository.insert(CUSTOMER_ID, KEY, TOTAL, ITEMS)).thenReturn(pending.id());
        when(repository.find(pending.id())).thenReturn(pending);

        assertThat(orders.prepare(KEY, REQUEST)).isEqualTo(new CheckoutService.Result(pending, true));

        var calls = inOrder(catalog, inventory, repository);
        calls.verify(catalog).lockForCheckout(2);
        calls.verify(catalog).lockForCheckout(9);
        calls.verify(inventory).reserveStock(2, 2);
        calls.verify(inventory).reserveStock(9, 1);
        calls.verify(repository).insert(CUSTOMER_ID, KEY, TOTAL, ITEMS);
    }

    @Test
    void rejectsAnOverflowingOrderTotalBeforeReservingStock() {
        when(catalog.lockForCheckout(2)).thenReturn(Optional.of(new CatalogService.PurchasableProduct(
                "Desk", "DESK", new BigDecimal("99999999999999999.99"))));

        assertThatExceptionOfType(UseCaseException.class).isThrownBy(() -> orders.prepare(KEY, REQUEST))
                .satisfies(error -> {
                    assertThat(error.error()).isEqualTo(UseCaseError.VALIDATION_ERROR);
                    assertThat(error.field()).isEqualTo("items");
                    assertThat(error.fieldMessage()).contains("order total");
                });
        verifyNoInteractions(inventory);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void declineRestoresStockOnlyWhenTheStatusTransitionSucceeds(int updatedRows) {
        var failed = order(OrderStatus.PAYMENT_FAILED);
        when(repository.transitionPending(failed.id(), failed.status())).thenReturn(updatedRows);
        when(repository.find(failed.id())).thenReturn(failed);

        assertThat(orders.finish(failed.id(), failed.status())).isEqualTo(failed);

        if (updatedRows == 0) {
            verifyNoInteractions(inventory);
        } else {
            var calls = inOrder(repository, inventory);
            calls.verify(repository).transitionPending(failed.id(), failed.status());
            calls.verify(repository).find(failed.id());
            calls.verify(inventory).increaseStock(2, 2);
            calls.verify(inventory).increaseStock(9, 1);
            calls.verifyNoMoreInteractions();
        }
    }

    private static Order order(OrderStatus status) {
        return new Order(7, status, ITEMS, TOTAL, Instant.EPOCH, Instant.EPOCH);
    }
}

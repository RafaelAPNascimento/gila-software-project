package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.exception.UseCaseError;
import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.application.model.CheckoutCommand;
import com.gilasoftware.commerce.domain.model.Order;
import com.gilasoftware.commerce.domain.model.OrderStatus;
import com.gilasoftware.commerce.domain.model.PaymentOutcome;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class CheckoutServiceTest {

    private static final UUID KEY = UUID.fromString("fbc7cda2-9a22-4321-ac1a-dd6de463b9fd");
    private static final CheckoutCommand.Customer CUSTOMER = new CheckoutCommand.Customer("Buyer", "buyer@example.com");
    private static final CheckoutCommand REQUEST = new CheckoutCommand(CUSTOMER, List.of(new CheckoutCommand.Item(1, 1)));
    private static final Order PENDING = order(OrderStatus.PENDING_PAYMENT);

    private final OrderTransactions transactions = mock(OrderTransactions.class);
    private final PaymentService payments = mock(PaymentService.class);
    private final CheckoutService checkout = new CheckoutService(transactions, payments);

    @Test
    void rejectsDuplicateProductsBeforePreparingAnOrder() {
        var request = new CheckoutCommand(CUSTOMER, List.of(new CheckoutCommand.Item(1, 1), new CheckoutCommand.Item(1, 2)));

        assertThatExceptionOfType(UseCaseException.class).isThrownBy(() -> checkout.checkout(KEY, request))
                .satisfies(error -> {
                    assertThat(error.error()).isEqualTo(UseCaseError.VALIDATION_ERROR);
                    assertThat(error.field()).isEqualTo("items");
                });
        verifyNoInteractions(transactions, payments);
    }

    @Test
    void replayReturnsTheExistingOrderWithoutCallingPayment() {
        var replay = new CheckoutService.Result(PENDING, false);
        when(transactions.prepare(KEY, REQUEST)).thenReturn(replay);

        assertThat(checkout.checkout(KEY, REQUEST)).isSameAs(replay);
        verifyNoInteractions(payments);
    }

    @ParameterizedTest
    @CsvSource({"APPROVED, CONFIRMED", "DECLINED, PAYMENT_FAILED"})
    void verifiedPaymentOutcomeFinalizesTheOrder(PaymentOutcome outcome, OrderStatus status) {
        when(transactions.prepare(KEY, REQUEST)).thenReturn(new CheckoutService.Result(PENDING, true));
        when(payments.charge(PENDING.id(), PENDING.total())).thenReturn(outcome);
        var finished = order(status);
        when(transactions.finish(PENDING.id(), status)).thenReturn(finished);

        assertThat(checkout.checkout(KEY, REQUEST)).isEqualTo(new CheckoutService.Result(finished, true));
    }

    @Test
    void unknownPaymentOutcomeLeavesThePreparedOrderPending() {
        var prepared = new CheckoutService.Result(PENDING, true);
        when(transactions.prepare(KEY, REQUEST)).thenReturn(prepared);
        when(payments.charge(PENDING.id(), PENDING.total())).thenReturn(PaymentOutcome.UNKNOWN);

        assertThat(checkout.checkout(KEY, REQUEST)).isSameAs(prepared);
        verify(transactions).prepare(KEY, REQUEST);
        verifyNoMoreInteractions(transactions);
    }

    private static Order order(OrderStatus status) {
        var price = new BigDecimal("29.99");
        return new Order(7, status, List.of(new Order.Item(1, "Desk", "DESK", price, 1, price)),
                price, Instant.EPOCH, Instant.EPOCH);
    }
}

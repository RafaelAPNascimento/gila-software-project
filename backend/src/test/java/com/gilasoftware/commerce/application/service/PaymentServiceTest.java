package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.application.port.PaymentGateway.Reply;
import com.gilasoftware.commerce.domain.model.PaymentOutcome;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentServiceTest {

    private static final BigDecimal TOTAL = new BigDecimal("29.99");
    private static final String PAYMENT_ID = "d42a00e1-b113-4798-921d-f01997f7eba0";
    private static final String PROCESSED_AT = "2026-11-30T12:00:00Z";

    @Test
    void classifiesVerifiedApprovalAndDecline() {
        assertThat(charge(new Reply(7, TOTAL, PAYMENT_ID, PROCESSED_AT, "APPROVED"))).isEqualTo(PaymentOutcome.APPROVED);
        assertThat(charge(new Reply(7, TOTAL, PAYMENT_ID, PROCESSED_AT, "DECLINED"))).isEqualTo(PaymentOutcome.DECLINED);
    }

    @Test
    void ambiguousAndMismatchedRepliesRemainUnknown() {
        assertThat(new PaymentService((id, amount) -> Optional.empty()).charge(7, TOTAL))
                .isEqualTo(PaymentOutcome.UNKNOWN);
        assertThat(charge(new Reply(8, TOTAL, PAYMENT_ID, PROCESSED_AT, "DECLINED"))).isEqualTo(PaymentOutcome.UNKNOWN);
        assertThat(charge(new Reply(7, new BigDecimal("29.98"), PAYMENT_ID, PROCESSED_AT, "APPROVED")))
                .isEqualTo(PaymentOutcome.UNKNOWN);
        assertThat(charge(new Reply(7, TOTAL, "bad-id", PROCESSED_AT, "APPROVED"))).isEqualTo(PaymentOutcome.UNKNOWN);
        assertThat(charge(new Reply(7, TOTAL, PAYMENT_ID, "2026-11-30T12:00:00+01:00", "DECLINED")))
                .isEqualTo(PaymentOutcome.UNKNOWN);
        assertThat(charge(new Reply(7, TOTAL, PAYMENT_ID, PROCESSED_AT, "OTHER"))).isEqualTo(PaymentOutcome.UNKNOWN);
    }

    private static PaymentOutcome charge(Reply reply) {
        return new PaymentService((id, amount) -> Optional.of(reply)).charge(7, TOTAL);
    }
}

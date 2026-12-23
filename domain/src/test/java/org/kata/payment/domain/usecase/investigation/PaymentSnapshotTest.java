package org.kata.payment.domain.usecase.investigation;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.model.Item;
import org.kata.payment.domain.model.Money;
import org.kata.payment.domain.model.Payment;
import org.kata.payment.domain.model.PaymentId;

import java.math.BigDecimal;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaymentSnapshotTest {

    @Test
    void capturesMinimalPaymentFactsAndTotalAtCreationTime() {
        var id = new PaymentId();
        var items = new ArrayList<>(java.util.List.of(
                new Item("first", new Money(new BigDecimal("12.50")), 2)));
        var payment = Payment.builder()
                .id(id)
                .paymentType(Payment.PaymentType.CREDIT_CARD)
                .items(items)
                .status(Payment.PaymentStatus.AUTHORIZED)
                .build();

        var snapshot = PaymentSnapshot.from(payment);
        items.add(new Item("later", new Money(new BigDecimal("99.00")), 1));
        payment.capture();

        assertEquals(id.id(), snapshot.id());
        assertEquals(Payment.PaymentType.CREDIT_CARD, snapshot.type());
        assertEquals(Payment.PaymentStatus.AUTHORIZED, snapshot.status());
        assertEquals(new Money(new BigDecimal("25.00")), snapshot.total());
    }
}
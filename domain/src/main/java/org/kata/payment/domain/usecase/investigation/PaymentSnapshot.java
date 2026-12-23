package org.kata.payment.domain.usecase.investigation;

import org.kata.payment.domain.model.Money;
import org.kata.payment.domain.model.Payment;

import java.util.Objects;

public record PaymentSnapshot(
        String id,
        Payment.PaymentType type,
        Payment.PaymentStatus status,
        Money total) {

    public PaymentSnapshot {
        Objects.requireNonNull(id);
        Objects.requireNonNull(type);
        Objects.requireNonNull(status);
        Objects.requireNonNull(total);
    }

    public static PaymentSnapshot from(Payment payment) {
        Objects.requireNonNull(payment);
        return new PaymentSnapshot(
                payment.getId().id(),
                payment.getPaymentType(),
                payment.getStatus(),
                payment.totalAmount());
    }
}
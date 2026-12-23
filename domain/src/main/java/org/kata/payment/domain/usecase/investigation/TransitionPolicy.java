package org.kata.payment.domain.usecase.investigation;

import org.kata.payment.domain.model.Payment;

import java.util.Set;

public final class TransitionPolicy {

    private TransitionPolicy() {}

    public static Set<Payment.PaymentStatus> allowedFrom(Payment.PaymentStatus status) {
        return switch (status) {
            case NEW -> Set.of(Payment.PaymentStatus.AUTHORIZED, Payment.PaymentStatus.CANCELED);
            case AUTHORIZED -> Set.of(Payment.PaymentStatus.CAPTURED, Payment.PaymentStatus.CANCELED);
            case CAPTURED, CANCELED -> Set.of();
        };
    }
}
package org.kata.payment.domain.usecase.investigation;

import java.util.List;

@FunctionalInterface
public interface PaymentHistory {
    List<Fact> forPayment(String paymentId);
}

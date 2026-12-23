package org.kata.payment.domain.usecase.investigation;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.model.Payment;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TransitionPolicyTest {

    @Test
    void allowedTransitionsMatchPaymentBehaviorForEveryStatus() {
        assertEquals(Set.of(Payment.PaymentStatus.AUTHORIZED, Payment.PaymentStatus.CANCELED),
                TransitionPolicy.allowedFrom(Payment.PaymentStatus.NEW));
        assertEquals(Set.of(Payment.PaymentStatus.CAPTURED, Payment.PaymentStatus.CANCELED),
                TransitionPolicy.allowedFrom(Payment.PaymentStatus.AUTHORIZED));
        assertEquals(Set.of(), TransitionPolicy.allowedFrom(Payment.PaymentStatus.CAPTURED));
        assertEquals(Set.of(), TransitionPolicy.allowedFrom(Payment.PaymentStatus.CANCELED));

        for (var status : Payment.PaymentStatus.values()) {
            var payment = Payment.builder().status(status).build();
            assertTransitionMatches(payment, Payment.PaymentStatus.AUTHORIZED, payment::authorize);
            assertTransitionMatches(payment, Payment.PaymentStatus.CAPTURED, payment::capture);
            assertTransitionMatches(payment, Payment.PaymentStatus.CANCELED, payment::cancel);
        }
    }

    private static void assertTransitionMatches(Payment payment, Payment.PaymentStatus target,
                                                Runnable transition) {
        if (TransitionPolicy.allowedFrom(payment.getStatus()).contains(target)) {
            transition.run();
            assertEquals(target, payment.getStatus());
        } else {
            assertThrows(IllegalStateException.class, transition::run);
        }
    }
}
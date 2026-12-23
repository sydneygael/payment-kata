package org.kata.payment.domain.usecase.investigation;

import org.kata.payment.domain.model.Payment;

import java.util.List;
import java.util.Set;

public record InvestigationContext(
        PaymentSnapshot snapshot,
        Set<Payment.PaymentStatus> allowedTransitions,
        String question,
        List<RunbookPassage> passages) {

    public InvestigationContext {
        allowedTransitions = Set.copyOf(allowedTransitions);
        passages = List.copyOf(passages);
    }
}
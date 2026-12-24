package org.kata.payment.domain.usecase.investigation;

import org.kata.payment.domain.model.Payment;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public record InvestigationContext(
        PaymentSnapshot snapshot,
        Set<Payment.PaymentStatus> allowedTransitions,
        String question,
        List<RunbookPassage> passages,
        InvestigationDeadline deadline,
        AtomicInteger toolCallCount) {

    public InvestigationContext {
        allowedTransitions = Set.copyOf(allowedTransitions);
        passages = List.copyOf(passages);
    }

    public InvestigationContext(PaymentSnapshot snapshot, Set<Payment.PaymentStatus> allowedTransitions,
                                String question, List<RunbookPassage> passages, InvestigationDeadline deadline) {
        this(snapshot, allowedTransitions, question, passages, deadline, new AtomicInteger());
    }
}
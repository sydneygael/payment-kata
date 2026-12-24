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
        AtomicInteger toolCallCount,
        List<Fact> history,
        List<Turn> previousTurns) {

    public record Turn(String question, String summary) {}

    public InvestigationContext(PaymentSnapshot snapshot, Set<Payment.PaymentStatus> allowedTransitions,
                                String question, List<RunbookPassage> passages, InvestigationDeadline deadline,
                                AtomicInteger toolCallCount) {
        this(snapshot, allowedTransitions, question, passages, deadline, toolCallCount, List.of(), List.of());
    }

    public InvestigationContext {
        allowedTransitions = Set.copyOf(allowedTransitions);
        passages = List.copyOf(passages);
        history = List.copyOf(history);
        previousTurns = List.copyOf(previousTurns);
    }

    public InvestigationContext(PaymentSnapshot snapshot, Set<Payment.PaymentStatus> allowedTransitions,
                                String question, List<RunbookPassage> passages, InvestigationDeadline deadline) {
        this(snapshot, allowedTransitions, question, passages, deadline, new AtomicInteger());
    }
}

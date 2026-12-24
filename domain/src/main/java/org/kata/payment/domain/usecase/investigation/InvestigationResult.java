package org.kata.payment.domain.usecase.investigation;

import org.kata.payment.domain.model.Payment;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

public record InvestigationResult(
        String investigationId,
        String paymentId,
        Payment.PaymentStatus status,
        Assessment assessment,
        String summary,
        List<Fact> facts,
        List<Hypothesis> hypotheses,
        List<String> recommendedChecks,
        List<Citation> citations) {

    private static final String HUMAN_REVIEW_NOTICE = "Any action on this payment requires human review.";

    public InvestigationResult {
        facts = List.copyOf(facts);
        hypotheses = List.copyOf(hypotheses);
        recommendedChecks = List.copyOf(recommendedChecks);
        citations = List.copyOf(citations);
    }

    static InvestigationResult from(PaymentSnapshot snapshot, ModelAnswer answer,
                                    List<Fact> facts, List<Citation> citations) {
        return new InvestigationResult(
                UUID.randomUUID().toString(),
                snapshot.id(),
                snapshot.status(),
                answer.assessment(),
                answer.summary(),
                facts,
                answer.hypotheses(),
                Stream.concat(Stream.of(HUMAN_REVIEW_NOTICE), answer.recommendedChecks().stream()).toList(),
                citations);
    }
}
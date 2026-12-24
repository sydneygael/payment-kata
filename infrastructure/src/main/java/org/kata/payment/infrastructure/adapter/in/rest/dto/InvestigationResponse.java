package org.kata.payment.infrastructure.adapter.in.rest.dto;

import org.kata.payment.domain.usecase.investigation.Assessment;
import org.kata.payment.domain.usecase.investigation.InvestigationResult;
import org.kata.payment.domain.model.Payment;

import java.util.List;

public record InvestigationResponse(
        String investigationId,
        String paymentId,
        Payment.PaymentStatus status,
        Assessment assessment,
        String summary,
        List<FactResponse> facts,
        List<HypothesisResponse> hypotheses,
        List<String> recommendedChecks,
        List<CitationResponse> citations) {

    public static InvestigationResponse from(InvestigationResult result) {
        return new InvestigationResponse(
                result.investigationId(),
                result.paymentId(),
                result.status(),
                result.assessment(),
                result.summary(),
                result.facts().stream().map(fact -> new FactResponse(fact.statement(), fact.sourceId())).toList(),
                result.hypotheses().stream()
                        .map(hypothesis -> new HypothesisResponse(hypothesis.statement(), hypothesis.sourceIds()))
                        .toList(),
                result.recommendedChecks(),
                result.citations().stream()
                        .map(citation -> new CitationResponse(citation.sourceId(), citation.title(), citation.section()))
                        .toList());
    }

    public record FactResponse(String statement, String sourceId) {}

    public record HypothesisResponse(String statement, List<String> sourceIds) {}

    public record CitationResponse(String sourceId, String title, String section) {}
}
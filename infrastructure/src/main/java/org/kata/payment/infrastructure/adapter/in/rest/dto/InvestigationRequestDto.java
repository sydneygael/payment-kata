package org.kata.payment.infrastructure.adapter.in.rest.dto;

public record InvestigationRequestDto(String paymentId, String question, String sessionId) {
    public InvestigationRequestDto(String paymentId, String question) {
        this(paymentId, question, null);
    }
}

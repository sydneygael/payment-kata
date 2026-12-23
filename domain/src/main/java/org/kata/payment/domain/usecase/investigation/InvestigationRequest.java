package org.kata.payment.domain.usecase.investigation;

import java.util.UUID;

public record InvestigationRequest(String paymentId, String question) {

    private static final int MAX_QUESTION_LENGTH = 2000;

    public InvestigationRequest {
        if (!isCanonicalUuid(paymentId) || question == null || question.isBlank()
                || question.length() > MAX_QUESTION_LENGTH) {
            throw new InvalidInvestigationRequest();
        }
    }

    private static boolean isCanonicalUuid(String value) {
        if (value == null) {
            return false;
        }
        try {
            return UUID.fromString(value).toString().equalsIgnoreCase(value);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
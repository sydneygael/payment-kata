package org.kata.payment.domain.usecase.investigation;

import java.util.UUID;
import java.util.regex.Pattern;

public record InvestigationRequest(String paymentId, String question) {

    private static final int MAX_QUESTION_LENGTH = 2000;
    private static final Pattern POSITIVE_INTEGER = Pattern.compile("[1-9][0-9]{0,18}");

    public InvestigationRequest {
        if (!(isCanonicalUuid(paymentId) || isJpaIdentifier(paymentId)) || question == null || question.isBlank()
                || question.length() > MAX_QUESTION_LENGTH) {
            throw new InvalidInvestigationRequest();
        }
    }

    private static boolean isJpaIdentifier(String value) {
        if (value == null || !POSITIVE_INTEGER.matcher(value).matches()) {
            return false;
        }
        try {
            return Long.parseLong(value) > 0;
        } catch (NumberFormatException exception) {
            return false;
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
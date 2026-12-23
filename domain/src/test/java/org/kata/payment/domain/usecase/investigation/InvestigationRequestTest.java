package org.kata.payment.domain.usecase.investigation;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InvestigationRequestTest {

    @Test
    void acceptsCanonicalPaymentIdAndQuestionAtMaximumLength() {
        var paymentId = UUID.randomUUID().toString();
        var question = "q".repeat(2000);

        var request = new InvestigationRequest(paymentId, question);

        assertEquals(paymentId, request.paymentId());
        assertEquals(question, request.question());
    }

    @Test
    void rejectsNonCanonicalPaymentId() {
        assertThrows(InvalidInvestigationRequest.class,
                () -> new InvestigationRequest("1-1-1-1-1", "Why is this pending?"));
    }

    @Test
    void rejectsBlankQuestion() {
        assertThrows(InvalidInvestigationRequest.class,
                () -> new InvestigationRequest(UUID.randomUUID().toString(), "  \n\t"));
    }

    @Test
    void rejectsQuestionLongerThanMaximum() {
        assertThrows(InvalidInvestigationRequest.class,
                () -> new InvestigationRequest(UUID.randomUUID().toString(), "q".repeat(2001)));
    }
}
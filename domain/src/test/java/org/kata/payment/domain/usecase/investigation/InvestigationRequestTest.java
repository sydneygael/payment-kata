package org.kata.payment.domain.usecase.investigation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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
    void acceptsThePositiveIntegerPaymentIdAssignedByJpaStorage() {
        assertEquals("42", new InvestigationRequest("42", "Why is this pending?").paymentId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "007", "1.5", "9223372036854775808"})
    void rejectsNumbersThatJpaStorageCannotAssign(String paymentId) {
        assertThrows(InvalidInvestigationRequest.class,
                () -> new InvestigationRequest(paymentId, "Why is this pending?"));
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
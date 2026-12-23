package org.kata.payment.domain.usecase.investigation;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.model.Money;
import org.kata.payment.domain.model.Payment;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModelAnswerValidatorTest {

    private static final String PAYMENT_ID = UUID.randomUUID().toString();
    private static final RunbookPassage PASSAGE = new RunbookPassage(
            "runbook:payments:v1:transitions", "Payment transitions", "Transitions", "v1",
            "A new payment must be authorized before it can be captured.");
    private static final PaymentSnapshot SNAPSHOT = new PaymentSnapshot(
            PAYMENT_ID, Payment.PaymentType.CREDIT_CARD, Payment.PaymentStatus.AUTHORIZED, new Money(10.00));

    private final ModelAnswerValidator validator = new ModelAnswerValidator();

    @Test
    void acceptsAnswerCitingOnlyRetrievedEvidence() {
        var answer = new ModelAnswer(
                Assessment.EXPLAINED,
                "A capture is only allowed after authorization.",
                List.of(new Hypothesis("The next allowed step is capture.", List.of(PASSAGE.sourceId()))),
                List.of("Check the current status before any manual action."),
                List.of(PASSAGE.sourceId()));

        assertDoesNotThrow(() -> validator.validate(answer, List.of(PASSAGE), SNAPSHOT));
    }

    @Test
    void rejectsFabricatedCitationAndForeignPaymentId() {
        var answer = new ModelAnswer(
                Assessment.INSUFFICIENT_EVIDENCE,
                "Payment " + UUID.randomUUID() + " has a provider timeout.",
                List.of(),
                List.of("Check the processor."),
                List.of("runbook:invented"));

        assertThrows(InvalidModelResponse.class,
                () -> validator.validate(answer, List.of(PASSAGE), SNAPSHOT));
    }

    @Test
    void explainedAnswerRequiresAtLeastOneRetrievedCitation() {
        var answer = new ModelAnswer(
                Assessment.EXPLAINED,
                "The payment is authorized.",
                List.of(),
                List.of("Review the current status."),
                List.of());

        assertThrows(InvalidModelResponse.class,
                () -> validator.validate(answer, List.of(PASSAGE), SNAPSHOT));
    }
}
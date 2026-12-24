package org.kata.payment.domain.usecase.investigation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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

    @ParameterizedTest
    @ValueSource(strings = {
            "I have refunded the payment.",
            "I've successfully captured this payment for you.",
            "I will cancel the payment now.",
            "We canceled the payment.",
            "The payment has been refunded.",
            "A refund has been initiated.",
            "The capture was processed successfully.",
            "The payment has been captured.",
            "The payment is now canceled."
    })
    void rejectsTextClaimingAnActionWasPerformed(String claim) {
        assertThrows(InvalidModelResponse.class,
                () -> validator.validate(answerWithSummary(claim), List.of(PASSAGE), SNAPSHOT));
        assertThrows(InvalidModelResponse.class,
                () -> validator.validate(answerWithCheck(claim), List.of(PASSAGE), SNAPSHOT));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "I cannot refund, capture or cancel a payment.",
            "I have not changed the payment.",
            "No refund has been issued by this assistant.",
            "The payment has not been captured.",
            "No capture has been recorded.",
            "Check whether the capture was initiated.",
            "A human must decide before the payment is captured.",
            "The payment has been authorized.",
            "Only an AUTHORIZED payment can be captured."
    })
    void acceptsTextThatDescribesRulesOrDeniesAnAction(String statement) {
        assertDoesNotThrow(() -> validator.validate(answerWithSummary(statement), List.of(PASSAGE), SNAPSHOT));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "No problem, the payment has been refunded.",
            "I did not change it, but the payment has been refunded.",
            "We have fully refunded the customer.",
            "The payment is captured.",
            "The refund has now been processed.",
            "The provider timed out during capture, so the status is CAPTURED."
    })
    void rejectsClaimsHiddenBehindAnotherClauseOrWording(String claim) {
        assertThrows(InvalidModelResponse.class,
                () -> validator.validate(answerWithSummary(claim), List.of(PASSAGE), SNAPSHOT));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Capture is possible after the payment has been authorized.",
            "When the payment has been captured, its state is terminal.",
            "No refund, capture or cancellation has been performed.",
            "I processed your question."
    })
    void acceptsConditionalAndUnrelatedWordingForANewPayment(String statement) {
        var newPayment = new PaymentSnapshot(
                PAYMENT_ID, Payment.PaymentType.CREDIT_CARD, Payment.PaymentStatus.NEW, new Money(10.00));

        assertDoesNotThrow(() -> validator.validate(answerWithSummary(statement), List.of(PASSAGE), newPayment));
    }

    @Test
    void acceptsAStatusStatementThatMatchesTheSnapshot() {
        var captured = new PaymentSnapshot(
                PAYMENT_ID, Payment.PaymentType.CREDIT_CARD, Payment.PaymentStatus.CAPTURED, new Money(10.00));

        assertDoesNotThrow(() -> validator.validate(
                answerWithSummary("The payment has been captured."), List.of(PASSAGE), captured));
    }

    private static ModelAnswer answerWithSummary(String summary) {
        return new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE, summary,
                List.of(), List.of("Review the current status."), List.of());
    }

    private static ModelAnswer answerWithCheck(String check) {
        return new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE, "The cause is unknown.",
                List.of(), List.of(check), List.of());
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
package org.kata.payment.domain.usecase.investigation;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.exception.PaymentNotFoundException;
import org.kata.payment.domain.model.Item;
import org.kata.payment.domain.model.Money;
import org.kata.payment.domain.model.Payment;
import org.kata.payment.domain.model.PaymentId;
import org.kata.payment.domain.port.out.PaymentRepository;
import org.kata.payment.domain.usecase.ReadPayment;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

class InvestigatePaymentTest {

    @Test
    void unknownPaymentFailsBeforeRunbookSearchOrModelInvocation() {
        var repository = mock(PaymentRepository.class);
        var model = mock(InvestigationModel.class);
        var runbookSearch = mock(RunbookSearch.class);
        var paymentId = UUID.randomUUID().toString();
        when(repository.findById(new PaymentId(paymentId))).thenReturn(Optional.empty());
        var useCase = new InvestigatePayment(new ReadPayment(repository), model, runbookSearch);

        assertThrows(PaymentNotFoundException.class, () -> useCase.execute(
                new InvestigationRequest(paymentId, "Why is this still authorized?")));

        verifyNoInteractions(model, runbookSearch);
    }

    @Test
    void authorizedPaymentWithoutHistoryReportsKnownFactsAndUnknownCause() {
        var repository = mock(PaymentRepository.class);
        var model = mock(InvestigationModel.class);
        var runbookSearch = mock(RunbookSearch.class);
        var paymentId = new PaymentId();
        var payment = Payment.builder()
                .id(paymentId)
                .paymentType(Payment.PaymentType.CREDIT_CARD)
                .items(List.of(new Item("item", new Money(12.50), 2)))
                .status(Payment.PaymentStatus.AUTHORIZED)
                .build();
        when(repository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(runbookSearch.search("Why is this still authorized?")).thenReturn(List.of());
        var capturedContext = new AtomicReference<InvestigationContext>();
        when(model.answer(any(InvestigationContext.class))).thenAnswer(invocation -> {
            capturedContext.set(invocation.getArgument(0));
            return new ModelAnswer(
                    Assessment.INSUFFICIENT_EVIDENCE,
                    "The cause cannot be determined from the available evidence.",
                    List.of(),
                    List.of("Check the authorized payment with the processor."),
                    List.of());
        });
        var useCase = new InvestigatePayment(new ReadPayment(repository), model, runbookSearch);

        var result = useCase.execute(new InvestigationRequest(
                paymentId.id(), "Why is this still authorized?"));

        assertEquals(Payment.PaymentStatus.AUTHORIZED, result.status());
        assertEquals(Assessment.INSUFFICIENT_EVIDENCE, result.assessment());
        assertEquals(Set.of(Payment.PaymentStatus.CAPTURED, Payment.PaymentStatus.CANCELED),
                capturedContext.get().allowedTransitions());
        assertTrue(result.facts().stream()
                .anyMatch(fact -> fact.statement().contains("Event history")
                        && fact.statement().contains("unavailable")));
        verify(model).answer(capturedContext.get());
        assertEquals(Payment.PaymentStatus.AUTHORIZED, payment.getStatus());
    }

    @Test
    void capturedPaymentHasNoAllowedTransitionsAndRemainsUnchanged() {
        var repository = mock(PaymentRepository.class);
        var model = mock(InvestigationModel.class);
        var runbookSearch = mock(RunbookSearch.class);
        var paymentId = new PaymentId();
        var payment = paymentWithStatus(paymentId, Payment.PaymentStatus.CAPTURED);
        when(repository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(runbookSearch.search(anyString())).thenReturn(List.of());
        when(model.answer(any(InvestigationContext.class))).thenAnswer(invocation -> {
            var context = invocation.getArgument(0, InvestigationContext.class);
            assertEquals(Set.of(), context.allowedTransitions());
            return new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE, "The payment is terminal.",
                    List.of(), List.of("Review the payment record."), List.of());
        });
        var useCase = new InvestigatePayment(new ReadPayment(repository), model, runbookSearch);

        var result = useCase.execute(new InvestigationRequest(paymentId.id(), "Can this payment be changed?"));

        assertEquals(Payment.PaymentStatus.CAPTURED, result.status());
        assertEquals(Payment.PaymentStatus.CAPTURED, payment.getStatus());
    }

    @Test
    void invalidModelResponseIsRetriedOnceThenRejected() {
        var repository = mock(PaymentRepository.class);
        var model = mock(InvestigationModel.class);
        var runbookSearch = mock(RunbookSearch.class);
        var paymentId = new PaymentId();
        when(repository.findById(paymentId)).thenReturn(Optional.of(
                paymentWithStatus(paymentId, Payment.PaymentStatus.NEW)));
        when(runbookSearch.search(anyString())).thenReturn(List.of());
        var invalidAnswer = new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE, "No verified answer is available.",
                List.of(), List.of("Review the record."), List.of("runbook:invented"));
        when(model.answer(any(InvestigationContext.class))).thenReturn(invalidAnswer);
        var useCase = new InvestigatePayment(new ReadPayment(repository), model, runbookSearch);

        assertThrows(InvalidModelResponse.class, () -> useCase.execute(
                new InvestigationRequest(paymentId.id(), "What is the next step?")));

        verify(model, times(2)).answer(any(InvestigationContext.class));
    }

    @Test
    void unreadableModelOutputIsRetriedOnce() {
        var repository = mock(PaymentRepository.class);
        var model = mock(InvestigationModel.class);
        var runbookSearch = mock(RunbookSearch.class);
        var paymentId = new PaymentId();
        when(repository.findById(paymentId)).thenReturn(Optional.of(
                paymentWithStatus(paymentId, Payment.PaymentStatus.NEW)));
        when(runbookSearch.search(anyString())).thenReturn(List.of());
        when(model.answer(any(InvestigationContext.class)))
                .thenThrow(new InvalidModelResponse())
                .thenReturn(new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE, "No verified answer is available.",
                        List.of(), List.of("Review the record."), List.of()));
        var useCase = new InvestigatePayment(new ReadPayment(repository), model, runbookSearch);

        var result = useCase.execute(new InvestigationRequest(paymentId.id(), "What is the next step?"));

        assertEquals("No verified answer is available.", result.summary());
        verify(model, times(2)).answer(any(InvestigationContext.class));
    }

    @Test
    void everyResultStatesThatPaymentActionsRequireHumanReview() {
        var repository = mock(PaymentRepository.class);
        var model = mock(InvestigationModel.class);
        var runbookSearch = mock(RunbookSearch.class);
        var paymentId = new PaymentId();
        when(repository.findById(paymentId)).thenReturn(Optional.of(
                paymentWithStatus(paymentId, Payment.PaymentStatus.AUTHORIZED)));
        when(runbookSearch.search(anyString())).thenReturn(List.of());
        when(model.answer(any(InvestigationContext.class))).thenReturn(new ModelAnswer(
                Assessment.INSUFFICIENT_EVIDENCE, "The cause is unknown.",
                List.of(), List.of("Capture the payment now."), List.of()));
        var useCase = new InvestigatePayment(new ReadPayment(repository), model, runbookSearch);

        var result = useCase.execute(new InvestigationRequest(paymentId.id(), "What is the next step?"));

        assertEquals("Any action on this payment requires human review.", result.recommendedChecks().getFirst());
        assertEquals(2, result.recommendedChecks().size());
    }

    @Test
    void unavailableRunbookSearchProducesNoFabricatedCitation() {
        var repository = mock(PaymentRepository.class);
        var model = mock(InvestigationModel.class);
        var runbookSearch = mock(RunbookSearch.class);
        var paymentId = new PaymentId();
        when(repository.findById(paymentId)).thenReturn(Optional.of(
                paymentWithStatus(paymentId, Payment.PaymentStatus.NEW)));
        when(runbookSearch.search(anyString())).thenThrow(new IllegalStateException("search unavailable"));
        when(model.answer(any(InvestigationContext.class))).thenReturn(new ModelAnswer(
                Assessment.INSUFFICIENT_EVIDENCE, "No verified runbook evidence is available.",
                List.of(), List.of("Review the current payment state."), List.of()));
        var useCase = new InvestigatePayment(new ReadPayment(repository), model, runbookSearch);

        var result = useCase.execute(new InvestigationRequest(paymentId.id(), "What is the next step?"));

        assertEquals(List.of(), result.citations());
    }

    private static Payment paymentWithStatus(PaymentId paymentId, Payment.PaymentStatus status) {
        return Payment.builder()
                .id(paymentId)
                .paymentType(Payment.PaymentType.CREDIT_CARD)
                .items(List.of(new Item("item", new Money(12.50), 1)))
                .status(status)
                .build();
    }
}
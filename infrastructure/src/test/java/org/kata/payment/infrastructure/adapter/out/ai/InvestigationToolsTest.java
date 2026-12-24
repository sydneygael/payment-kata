package org.kata.payment.infrastructure.adapter.out.ai;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.kata.payment.domain.model.Money;
import org.kata.payment.domain.model.Payment;
import org.kata.payment.domain.usecase.investigation.InvestigationContext;
import org.kata.payment.domain.usecase.investigation.InvestigationDeadline;
import org.kata.payment.domain.usecase.investigation.PaymentSnapshot;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;

class InvestigationToolsTest {

    @Test
    void toolCallBudgetIsSharedByAllModelAttemptsOfOneRequest() {
        var context = new InvestigationContext(
                new PaymentSnapshot("81a6dd50-3a65-4b13-900b-761f30b27902", Payment.PaymentType.CREDIT_CARD,
                        Payment.PaymentStatus.AUTHORIZED, new Money(12.50)),
                Set.of(), "Why is this payment still authorized?", List.of(),
                InvestigationDeadline.after(Duration.ofSeconds(1)));
        var meterRegistry = new SimpleMeterRegistry();
        new InvestigationTools(context, 1, meterRegistry).getPaymentSnapshot();

        var retryTools = new InvestigationTools(context, 1, meterRegistry);

        assertThrows(IllegalStateException.class, retryTools::getAllowedTransitions);
    }
}

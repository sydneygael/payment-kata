package org.kata.payment.infrastructure.adapter.out.ai;

import io.micrometer.core.instrument.MeterRegistry;
import org.kata.payment.domain.model.Payment;
import org.kata.payment.domain.usecase.investigation.InvestigationContext;
import org.kata.payment.domain.usecase.investigation.PaymentSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;

import java.util.List;

public class InvestigationTools {

    private static final Logger LOGGER = LoggerFactory.getLogger(InvestigationTools.class);

    private final InvestigationContext context;
    private final int maximumCalls;
    private final MeterRegistry meterRegistry;

    public InvestigationTools(InvestigationContext context, int maximumCalls, MeterRegistry meterRegistry) {
        this.context = context;
        this.maximumCalls = maximumCalls;
        this.meterRegistry = meterRegistry;
    }

    @Tool(description = "Read the immutable snapshot for the payment already bound to this investigation. Takes no payment identifier.")
    public PaymentSnapshot getPaymentSnapshot() {
        countCall("getPaymentSnapshot");
        return context.snapshot();
    }

    @Tool(description = "Read deterministic allowed next statuses for the payment already bound to this investigation.")
    public List<Payment.PaymentStatus> getAllowedTransitions() {
        countCall("getAllowedTransitions");
        return context.allowedTransitions().stream().toList();
    }

    private void countCall(String toolName) {
        if (context.toolCallCount().incrementAndGet() > maximumCalls) {
            throw new IllegalStateException("Investigation tool-call budget exceeded");
        }
        meterRegistry.counter("payment.ai.tool.calls", "tool", toolName).increment();
        LOGGER.info("Investigation tool called name={}", toolName);
    }
}
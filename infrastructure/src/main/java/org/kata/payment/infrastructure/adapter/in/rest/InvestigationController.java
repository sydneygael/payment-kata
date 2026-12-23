package org.kata.payment.infrastructure.adapter.in.rest;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.kata.payment.domain.exception.PaymentNotFoundException;
import org.kata.payment.domain.usecase.investigation.Citation;
import org.kata.payment.domain.usecase.investigation.InvalidModelResponse;
import org.kata.payment.domain.usecase.investigation.InvestigationTimeout;
import org.kata.payment.domain.usecase.investigation.InvestigatePayment;
import org.kata.payment.domain.usecase.investigation.InvestigationRequest;
import org.kata.payment.domain.usecase.investigation.InvestigationResult;
import org.kata.payment.domain.usecase.investigation.InvestigationUnavailable;
import org.kata.payment.domain.usecase.investigation.InvalidInvestigationRequest;
import org.kata.payment.infrastructure.adapter.in.rest.dto.InvestigationRequestDto;
import org.kata.payment.infrastructure.adapter.in.rest.dto.InvestigationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Locale;

@RestController
@RequestMapping("/ai/investigations")
@Tag(name = "Payment AI Investigations", description = "Read-only investigations of synthetic payments")
public class InvestigationController {

    private static final Logger LOGGER = LoggerFactory.getLogger(InvestigationController.class);

    private final ObjectProvider<InvestigatePayment> investigatePaymentProvider;
    private final MeterRegistry meterRegistry;

    public InvestigationController(ObjectProvider<InvestigatePayment> investigatePaymentProvider,
                                   ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this.investigatePaymentProvider = investigatePaymentProvider;
        this.meterRegistry = meterRegistryProvider.getIfAvailable(SimpleMeterRegistry::new);
    }

    @PostMapping
    @Operation(summary = "Investigate a payment using verified read-only evidence")
    public ResponseEntity<InvestigationResponse> investigate(@RequestBody InvestigationRequestDto request) {
        var started = System.nanoTime();
        var outcome = "error";
        try {
            var result = execute(request);
            outcome = result.assessment().name().toLowerCase(Locale.ROOT);
            LOGGER.info("Investigation completed investigationId={} outcome={} sources={}", result.investigationId(),
                    outcome, result.citations().stream().map(Citation::sourceId).toList());
            return ResponseEntity.ok(InvestigationResponse.from(result));
        } catch (RuntimeException exception) {
            outcome = outcomeOf(exception);
            throw exception;
        } finally {
            var duration = Duration.ofNanos(System.nanoTime() - started);
            meterRegistry.timer("payment.ai.investigations", "outcome", outcome).record(duration);
            LOGGER.info("Investigation finished outcome={} durationMs={}", outcome, duration.toMillis());
        }
    }

    private InvestigationResult execute(InvestigationRequestDto request) {
        if (request == null) {
            throw new InvalidInvestigationRequest();
        }
        var investigationRequest = new InvestigationRequest(request.paymentId(), request.question());
        var investigatePayment = investigatePaymentProvider.getIfAvailable();
        if (investigatePayment == null) {
            throw new InvestigationUnavailable();
        }
        return investigatePayment.execute(investigationRequest);
    }

    private static String outcomeOf(RuntimeException exception) {
        return switch (exception) {
            case InvalidInvestigationRequest ignored -> "invalid_request";
            case PaymentNotFoundException ignored -> "not_found";
            case InvestigationUnavailable ignored -> "unavailable";
            case InvestigationTimeout ignored -> "timeout";
            case InvalidModelResponse ignored -> "invalid_response";
            default -> "error";
        };
    }
}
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/ai/investigations")
@Tag(name = "Payment AI Investigations", description = "Read-only investigations of synthetic payments")
public class InvestigationController {

    private static final Logger LOGGER = LoggerFactory.getLogger(InvestigationController.class);

    private final ObjectProvider<InvestigatePayment> investigatePaymentProvider;
    private final MeterRegistry meterRegistry;
    private final ChatSessions sessions = new ChatSessions(Clock.systemUTC(), Duration.ofMinutes(15));

    @Value("${app.ai.session-token:${AI_SESSION_TOKEN:}}")
    private String sessionToken = "";

    public InvestigationController(ObjectProvider<InvestigatePayment> investigatePaymentProvider,
                                   ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this.investigatePaymentProvider = investigatePaymentProvider;
        this.meterRegistry = meterRegistryProvider.getIfAvailable(SimpleMeterRegistry::new);
    }

    @PostMapping
    @Operation(summary = "Investigate a payment using verified read-only evidence")
    public ResponseEntity<InvestigationResponse> investigate(@RequestBody InvestigationRequestDto request,
            Principal principal, @RequestHeader(value = "Authorization", required = false) String authorization) {
        var started = System.nanoTime();
        var outcome = "error";
        try {
            var caller = caller(principal, authorization);
            if (request != null && request.sessionId() != null && caller == null) {
                outcome = "unauthorized";
                return ResponseEntity.status(401).build();
            }
            var result = execute(request, caller);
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

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> reset(@PathVariable("sessionId") String sessionId,
            @RequestParam("paymentId") String paymentId, Principal principal,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        var caller = caller(principal, authorization);
        if (caller == null) {
            return ResponseEntity.status(401).build();
        }
        sessions.reset(caller, parseId(sessionId), paymentId);
        return ResponseEntity.noContent().build();
    }

    private String caller(Principal principal, String authorization) {
        if (principal != null) {
            return "principal:" + principal.getName();
        }
        if (sessionToken.length() >= 32 && authorization != null && MessageDigest.isEqual(
                ("Bearer " + sessionToken).getBytes(StandardCharsets.UTF_8),
                authorization.getBytes(StandardCharsets.UTF_8))) {
            return "local";
        }
        return null;
    }

    private static UUID parseId(String value) {
        try {
            var id = UUID.fromString(value);
            if (id.toString().equalsIgnoreCase(value)) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
            // Use the same error for all malformed identifiers.
        }
        throw new InvalidInvestigationRequest();
    }

    private InvestigationResult execute(InvestigationRequestDto request, String caller) {
        if (request == null) {
            throw new InvalidInvestigationRequest();
        }
        var investigationRequest = new InvestigationRequest(request.paymentId(), request.question());
        var investigatePayment = investigatePaymentProvider.getIfAvailable();
        if (investigatePayment == null) {
            throw new InvestigationUnavailable();
        }
        if (request.sessionId() == null) {
            return investigatePayment.execute(investigationRequest);
        }
        return sessions.run(caller, parseId(request.sessionId()), investigationRequest,
                turns -> investigatePayment.execute(investigationRequest, turns));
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

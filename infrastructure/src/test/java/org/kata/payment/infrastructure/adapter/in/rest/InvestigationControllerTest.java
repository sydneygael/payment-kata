package org.kata.payment.infrastructure.adapter.in.rest;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kata.payment.domain.exception.PaymentNotFoundException;
import org.kata.payment.domain.usecase.investigation.Assessment;
import org.kata.payment.domain.usecase.investigation.Fact;
import org.kata.payment.domain.usecase.investigation.InvestigatePayment;
import org.kata.payment.domain.usecase.investigation.InvestigationResult;
import org.kata.payment.domain.usecase.investigation.InvestigationTimeout;
import org.kata.payment.domain.usecase.investigation.InvestigationUnavailable;
import org.kata.payment.domain.usecase.investigation.InvalidModelResponse;
import org.kata.payment.domain.model.Payment;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InvestigationControllerTest {

    private StaticListableBeanFactory beanFactory;

    @BeforeEach
    void setUp() {
        beanFactory = new StaticListableBeanFactory();
    }

    @Test
    void disabledInvestigationEndpointReturnsServiceUnavailable() throws Exception {
        mvc().perform(post("/ai/investigations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(UUID.randomUUID().toString())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("AI investigations are unavailable."));
    }

    @Test
    void invalidRequestReturnsBadRequestWithoutLeakingExceptionMessage() throws Exception {
        mvc().perform(post("/ai/investigations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("not-a-uuid")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid investigation request."));
    }

    @Test
    void nullRequestBodyReturnsBadRequest() throws Exception {
        mvc().perform(post("/ai/investigations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid investigation request."));
    }

    @Test
    void unsupportedContentTypeIsRejectedAsAClientError() throws Exception {
        mvc().perform(post("/ai/investigations")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(request(UUID.randomUUID().toString())))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("Unsupported content type."));
    }

    @Test
    void mapsMissingPaymentToNotFoundWithoutLeakingIdentifier() throws Exception {
        var paymentId = UUID.randomUUID().toString();
        var investigatePayment = mock(InvestigatePayment.class);
        when(investigatePayment.execute(any())).thenThrow(new PaymentNotFoundException("secret " + paymentId));
        beanFactory.addBean("investigatePayment", investigatePayment);

        mvc().perform(post("/ai/investigations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(paymentId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Payment not found."));
    }

    @Test
    void mapsProviderAvailabilityTimeoutAndInvalidOutput() throws Exception {
        assertError(new InvestigationUnavailable(), 503,
                "AI investigations are unavailable.");
        assertError(new InvestigationTimeout(), 504,
                "AI investigation timed out.");
        assertError(new InvalidModelResponse(), 502,
                "AI provider returned an invalid response.");
    }

    @Test
    void mapsInvestigationResultToResponse() throws Exception {
        var paymentId = UUID.randomUUID().toString();
        var investigatePayment = mock(InvestigatePayment.class);
        when(investigatePayment.execute(any())).thenReturn(new InvestigationResult(
                UUID.randomUUID().toString(), paymentId, Payment.PaymentStatus.AUTHORIZED,
                Assessment.INSUFFICIENT_EVIDENCE, "The cause is unknown.",
                List.of(new Fact("Event history is unavailable.", "payment:" + paymentId + ":snapshot")),
                List.of(), List.of("Check the provider response."), List.of()));
        beanFactory.addBean("investigatePayment", investigatePayment);

        mvc().perform(post("/ai/investigations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(paymentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value(paymentId))
                .andExpect(jsonPath("$.status").value("AUTHORIZED"))
                .andExpect(jsonPath("$.assessment").value("INSUFFICIENT_EVIDENCE"))
                .andExpect(jsonPath("$.facts[0].statement").value("Event history is unavailable."));
    }

    @Test
    void measuresEachInvestigationByOutcomeOnly() throws Exception {
        var meterRegistry = new SimpleMeterRegistry();
        beanFactory.addBean("meterRegistry", meterRegistry);
        var investigatePayment = mock(InvestigatePayment.class);
        when(investigatePayment.execute(any())).thenThrow(new InvestigationTimeout());
        beanFactory.addBean("investigatePayment", investigatePayment);

        mvc().perform(post("/ai/investigations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request(UUID.randomUUID().toString())));

        var timer = meterRegistry.get("payment.ai.investigations").timer();
        assertEquals(1, timer.count());
        assertEquals(List.of(Tag.of("outcome", "timeout")), timer.getId().getTags());
    }

    @Test
    void sessionsRequireAuthenticationAndSupportReset() throws Exception {
        var id = UUID.randomUUID().toString();
        var body = request(id).replace("}", ",\"sessionId\":\"" + id + "\"}");
        var mvc = mvc();
        mvc.perform(post("/ai/investigations").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/ai/investigations/sessions/{sessionId}", id)
                        .param("paymentId", id).principal(() -> "alice"))
                .andExpect(status().isNoContent());
    }

    @Test
    void onlyAuthenticatedFollowUpsReceiveThePreviousAnswer() throws Exception {
        var service = mock(InvestigatePayment.class);
        var id = UUID.randomUUID().toString();
        var body = request(id).replace("}", ",\"sessionId\":\"" + id + "\"}");
        var result = new InvestigationResult(id, id, Payment.PaymentStatus.AUTHORIZED,
                Assessment.INSUFFICIENT_EVIDENCE, "Unknown.", List.of(), List.of(), List.of(), List.of());
        when(service.execute(any(), any())).thenReturn(result);
        beanFactory.addBean("investigatePayment", service);
        var mvc = mvc();
        for (String user : List.of("alice", "alice", "bob")) {
            mvc.perform(post("/ai/investigations").principal(() -> user)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
        }
        var order = org.mockito.Mockito.inOrder(service);
        order.verify(service).execute(any(), org.mockito.ArgumentMatchers.eq(List.of()));
        order.verify(service).execute(any(), org.mockito.ArgumentMatchers.eq(List.of(
                new org.kata.payment.domain.usecase.investigation.InvestigationContext.Turn(
                        "Why is this payment pending?", "Unknown."))));
        order.verify(service).execute(any(), org.mockito.ArgumentMatchers.eq(List.of()));
    }

    private void assertError(RuntimeException exception, int statusCode, String message) throws Exception {
        var investigatePayment = mock(InvestigatePayment.class);
        when(investigatePayment.execute(any())).thenThrow(exception);
        beanFactory.addBean("investigatePayment", investigatePayment);

        mvc().perform(post("/ai/investigations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(UUID.randomUUID().toString())))
                .andExpect(status().is(statusCode))
                .andExpect(jsonPath("$.message").value(message));

        beanFactory = new StaticListableBeanFactory();
    }

    private MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(new InvestigationController(
                        beanFactory.getBeanProvider(InvestigatePayment.class),
                        beanFactory.getBeanProvider(MeterRegistry.class)))
                .setControllerAdvice(new InvestigationControllerAdvice())
                .build();
    }

    private static String request(String paymentId) {
        return "{\"paymentId\":\"" + paymentId + "\",\"question\":\"Why is this payment pending?\"}";
    }
}

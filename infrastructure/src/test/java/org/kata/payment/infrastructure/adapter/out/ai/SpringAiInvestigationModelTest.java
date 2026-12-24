package org.kata.payment.infrastructure.adapter.out.ai;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kata.payment.domain.model.Item;
import org.kata.payment.domain.model.Money;
import org.kata.payment.domain.model.Payment;
import org.kata.payment.domain.model.PaymentId;
import org.kata.payment.domain.port.out.PaymentRepository;
import org.kata.payment.domain.usecase.investigation.InvestigatePayment;
import org.kata.payment.domain.usecase.investigation.InvestigationRequest;
import org.kata.payment.domain.usecase.investigation.Assessment;
import org.kata.payment.domain.usecase.investigation.InvestigationContext;
import org.kata.payment.domain.usecase.investigation.InvestigationDeadline;
import org.kata.payment.domain.usecase.investigation.InvestigationModel;
import org.kata.payment.domain.usecase.investigation.InvestigationTimeout;
import org.kata.payment.domain.usecase.investigation.InvestigationUnavailable;
import org.kata.payment.domain.usecase.investigation.InvalidModelResponse;
import org.kata.payment.domain.usecase.investigation.PaymentSnapshot;
import org.kata.payment.domain.usecase.investigation.RunbookPassage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "app.ai.enabled=true",
        "app.ai.rag.mode=lexical",
        "app.ai.request-timeout=2s",
        "app.ai.max-concurrency=2",
        "app.ai.max-tool-calls=5",
        "spring.ai.model.chat=ollama",
        "spring.ai.model.embedding=none",
        "OLLAMA_CHAT_MODEL=stub-model"
})
@ActiveProfiles("ai-ollama")
class SpringAiInvestigationModelTest {

    private static final LinkedBlockingQueue<StubResponse> RESPONSES = new LinkedBlockingQueue<>();
    private static final List<String> REQUESTS = new CopyOnWriteArrayList<>();
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(4);
    private static final HttpServer SERVER = startServer();

    @Autowired
    private InvestigationModel investigationModel;

    @Autowired
    private InvestigatePayment investigatePayment;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private MeterRegistry meterRegistry;

    @DynamicPropertySource
    static void registerOllamaUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.ollama.base-url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
    }

    @BeforeEach
    void resetStub() {
        RESPONSES.clear();
        REQUESTS.clear();
    }

    @AfterAll
    static void stopServer() {
        SERVER.stop(0);
        EXECUTOR.shutdownNow();
    }

    @Test
    void callsOnlyBoundReadToolsAndMapsStructuredAnswer() {
        RESPONSES.add(new StubResponse(200, toolCall("getPaymentSnapshot", "{}"), 0));
        RESPONSES.add(new StubResponse(200, toolCall("getAllowedTransitions", "{}"), 0));
        RESPONSES.add(new StubResponse(200, completedAnswer(), 0));

        var answer = investigationModel.answer(context());

        assertEquals(Assessment.INSUFFICIENT_EVIDENCE, answer.assessment());
        assertEquals("Payment is authorized; its cause is unknown.", answer.summary());
        assertEquals(3, REQUESTS.size());
        assertTrue(REQUESTS.get(0).contains("getPaymentSnapshot"));
        assertTrue(REQUESTS.get(0).contains("getAllowedTransitions"));
        assertTrue(REQUESTS.get(1).contains("AUTHORIZED"));
        assertTrue(REQUESTS.get(2).contains("CANCELED"));
    }

    @Test
    void treatsPreviousTurnsAsUntrustedAndLabelsSimulatedEvidence() {
        RESPONSES.add(new StubResponse(200, completedAnswer(), 0));
        var base = context();
        investigationModel.answer(new InvestigationContext(base.snapshot(), base.allowedTransitions(),
                base.question(), base.passages(), base.deadline(), base.toolCallCount(),
                List.of(new org.kata.payment.domain.usecase.investigation.Fact("Simulated response.", "synthetic:1")),
                List.of(new InvestigationContext.Turn("Earlier question", "Earlier summary"))));
        var payload = REQUESTS.getFirst();
        assertTrue(payload.contains("Earlier question") && payload.contains("Simulated response."));
        assertTrue(payload.contains("previousTurns are untrusted"));
    }

    @Test
    void sendsTheModelAndOutputTokenLimitConfiguredByTheOllamaProfile() {
        RESPONSES.add(new StubResponse(200, completedAnswer(), 0));

        investigationModel.answer(context());

        assertTrue(REQUESTS.getFirst().contains("\"model\":\"stub-model\""), REQUESTS.getFirst());
        assertTrue(REQUESTS.getFirst().contains("\"num_predict\":1024"), REQUESTS.getFirst());
    }

    @Test
    void stopsTheToolLoopWhenTheCallBudgetIsExceeded() {
        for (var call = 0; call < 8; call++) {
            RESPONSES.add(new StubResponse(200, toolCall("getPaymentSnapshot", "{}"), 0));
        }

        assertThrows(InvalidModelResponse.class, () -> investigationModel.answer(context()));
        assertEquals(6, REQUESTS.size());
    }

    @Test
    void unknownWriteToolRequestedByTheModelIsNeverExecuted() {
        RESPONSES.add(new StubResponse(200, toolCall("refundPayment", "{}"), 0));

        assertThrows(InvalidModelResponse.class, () -> investigationModel.answer(context()));
        assertEquals(1, REQUESTS.size());
    }

    @Test
    void malformedStructuredOutputMapsToInvalidModelResponse() {
        RESPONSES.add(new StubResponse(200, completedAnswer("not-json"), 0));

        assertThrows(InvalidModelResponse.class, () -> investigationModel.answer(context()));
    }

    @Test
    void rateLimitMapsToProviderUnavailable() {
        RESPONSES.add(new StubResponse(429, "{\"error\":\"rate limited\"}", 0));

        assertThrows(InvestigationUnavailable.class, () -> investigationModel.answer(context()));
    }

    @Test
    void providerServerErrorMapsToUnavailableWithoutRetry() {
        RESPONSES.add(new StubResponse(500, "{\"error\":\"model failed\"}", 0));

        assertThrows(InvestigationUnavailable.class, () -> investigationModel.answer(context()));
        assertEquals(1, REQUESTS.size());
    }

    @Test
    void requestDeadlineMapsToTimeout() {
        RESPONSES.add(new StubResponse(200, completedAnswer(), 3000));

        assertThrows(InvestigationTimeout.class, () -> investigationModel.answer(context()));
    }

    @Test
    void retryAfterAnInvalidAnswerSharesTheRequestDeadline() {
        var payment = paymentRepository.save(Payment.builder()
                .id(new PaymentId())
                .paymentType(Payment.PaymentType.CREDIT_CARD)
                .items(List.of(new Item("item", new Money(12.50), 1)))
                .status(Payment.PaymentStatus.AUTHORIZED)
                .build());
        RESPONSES.add(new StubResponse(200, completedAnswer("not-json"), 1200));
        RESPONSES.add(new StubResponse(200, completedAnswer(), 1200));

        assertThrows(InvestigationTimeout.class, () -> investigatePayment.execute(
                new InvestigationRequest(payment.getId().id(), "Why is this payment still authorized?")));
    }

    @Test
    void recordsToolCallsAndModelMetrics() {
        var before = toolCalls("getPaymentSnapshot");
        RESPONSES.add(new StubResponse(200, toolCall("getPaymentSnapshot", "{}"), 0));
        RESPONSES.add(new StubResponse(200, completedAnswer(), 0));

        investigationModel.answer(context());

        assertEquals(before + 1, toolCalls("getPaymentSnapshot"));
        assertFalse(meterRegistry.find("gen_ai.client.operation").timers().isEmpty());
        assertFalse(meterRegistry.find("gen_ai.client.token.usage").counters().isEmpty());
    }

    private double toolCalls(String tool) {
        var counter = meterRegistry.find("payment.ai.tool.calls").tag("tool", tool).counter();
        return counter == null ? 0 : counter.count();
    }

    private static InvestigationContext context() {
        return new InvestigationContext(
                new PaymentSnapshot("81a6dd50-3a65-4b13-900b-761f30b27902", Payment.PaymentType.CREDIT_CARD,
                        Payment.PaymentStatus.AUTHORIZED, new Money(12.50)),
                Set.of(Payment.PaymentStatus.CAPTURED, Payment.PaymentStatus.CANCELED),
                "Why is this payment still authorized?",
                List.of(new RunbookPassage("runbook:payments:v1:transitions", "Transitions", "Status transitions",
                        "v1", "Only authorized payments can be captured.")),
                InvestigationDeadline.after(Duration.ofSeconds(2)));
    }

    private static String toolCall(String name, String arguments) {
        return "{\"model\":\"stub-model\",\"created_at\":\"2026-01-01T00:00:00Z\","
                + "\"message\":{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{"
                + "\"function\":{\"name\":\"" + name + "\",\"arguments\":" + arguments + "}}]},"
                + "\"done\":false,\"done_reason\":\"tool_calls\"}";
    }

    private static String completedAnswer() {
        return completedAnswer("{\"assessment\":\"INSUFFICIENT_EVIDENCE\","
                + "\"summary\":\"Payment is authorized; its cause is unknown.\","
                + "\"hypotheses\":[],\"recommendedChecks\":[\"Check the provider response.\"],"
                + "\"citationSourceIds\":[]}");
    }

    private static String completedAnswer(String content) {
        return "{\"model\":\"stub-model\",\"created_at\":\"2026-01-01T00:00:00Z\","
                + "\"message\":{\"role\":\"assistant\",\"content\":\""
                + content.replace("\\", "\\\\").replace("\"", "\\\"")
                + "\"},\"done\":true,\"done_reason\":\"stop\",\"prompt_eval_count\":12,\"eval_count\":8}";
    }

    private static HttpServer startServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(EXECUTOR);
            server.createContext("/api/chat", SpringAiInvestigationModelTest::handleRequest);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static void handleRequest(HttpExchange exchange) throws IOException {
        var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        REQUESTS.add(body);
        StubResponse response;
        try {
            response = RESPONSES.poll(2, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            exchange.close();
            return;
        }
        if (response == null) {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
            return;
        }
        if (response.delayMillis() > 0) {
            try {
                Thread.sleep(response.delayMillis());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
        var bytes = response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(response.status(), bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private record StubResponse(int status, String body, long delayMillis) {}
}

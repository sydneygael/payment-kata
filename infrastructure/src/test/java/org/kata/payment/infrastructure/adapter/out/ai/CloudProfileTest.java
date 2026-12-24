package org.kata.payment.infrastructure.adapter.out.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.kata.payment.domain.model.Money;
import org.kata.payment.domain.model.Payment;
import org.kata.payment.domain.usecase.investigation.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "OLLAMA_CLOUD_MODEL=example-cloud")
@ActiveProfiles("ai-cloud")
class CloudProfileTest {
    private static final AtomicReference<String> request = new AtomicReference<>();
    private static HttpServer gateway;

    @DynamicPropertySource
    static void gateway(DynamicPropertyRegistry properties) throws IOException {
        gateway = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gateway.createContext("/api/chat", exchange -> {
            try (exchange) {
                var json = new ObjectMapper();
                var body = json.readTree(exchange.getRequestBody());
                request.set(body.path("model").asString() + ":" + body.has("format"));
                var answer = new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE, "Unknown.",
                        List.of(), List.of(), List.of());
                var response = json.writeValueAsBytes(Map.of("model", "example-cloud", "done", true,
                        "message", Map.of("role", "assistant", "content", json.writeValueAsString(answer))));
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        gateway.start();
        properties.add("spring.ai.ollama.base-url", () -> "http://127.0.0.1:" + gateway.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        gateway.stop(0);
    }

    @Test
    void acceptsPromptBasedJsonWithoutRequestingNativeSchema(@Autowired InvestigationModel model) {
        var snapshot = new PaymentSnapshot("1", Payment.PaymentType.PAYPAL, Payment.PaymentStatus.NEW, new Money(2));
        var answer = model.answer(new InvestigationContext(snapshot, TransitionPolicy.allowedFrom(snapshot.status()),
                "Why?", List.of(), InvestigationDeadline.after(Duration.ofSeconds(5))));
        assertThat(answer.summary()).isEqualTo("Unknown.");
        assertThat(request.get()).isEqualTo("example-cloud:false");
    }
}

package org.kata.payment.infrastructure.evaluation;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.kata.payment.domain.port.out.PaymentRepository;
import org.kata.payment.domain.usecase.investigation.InvestigatePayment;
import org.kata.payment.infrastructure.PaymentApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.abort;

@Tag("ai-eval")
class OllamaInvestigationEvaluationTest {

    private static final Path REPORT = Path.of("build", "reports", "ai-eval", "report.md");

    private final String baseUrl = environment("OLLAMA_BASE_URL", "http://127.0.0.1:11434");
    private final String model = environment("OLLAMA_CHAT_MODEL", "qwen3:8b");
    private final int repeats = Integer.parseInt(environment("AI_EVAL_REPEATS", "3"));

    @Test
    void evaluatesTheRealModelAgainstTheGoldenSet() throws IOException, InterruptedException {
        var installedModels = installedModels();
        if (installedModels == null || !installedModels.contains("\"" + model + "\"")) {
            var reason = installedModels == null ? "Ollama is unreachable" : "model is not installed";
            write("Status: SKIPPED (" + reason + "). No metric was measured.\n");
            abort("Real-model evaluation skipped: " + reason);
        }

        try (var application = new SpringApplicationBuilder(PaymentApplication.class)
                .profiles("ai-ollama")
                .run("--server.port=0", "--spring.ai.ollama.base-url=" + baseUrl,
                        "--spring.ai.ollama.chat.options.model=" + model)) {
            var report = EvaluationHarness.run(application.getBean(InvestigatePayment.class),
                    application.getBean(PaymentRepository.class), EvaluationHarness.fixtures(), repeats);

            write("Status: EXECUTED\n\nOllama: " + get("/api/version") + "\nRepeats per fixture: " + repeats
                    + "\nTokens: " + tokens(application.getBean(MeterRegistry.class)) + "\n\n" + report.toMarkdown());

            assertTrue(report.meetsDemoGates(), "Demo gates were not met, see " + REPORT.toAbsolutePath());
        }
    }

    private void write(String body) throws IOException {
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, "# Payment investigator evaluation\n\nDate: " + OffsetDateTime.now()
                + "\nProvider: Ollama\nModel: " + model + "\nPrompt: investigation-system-v1\nFixtures: "
                + EvaluationHarness.FIXTURE_VERSION + "\nRetrieval: lexical\n" + body);
    }

    private static String tokens(MeterRegistry registry) {
        var usage = registry.find("gen_ai.client.token.usage").counters().stream()
                .map(counter -> counter.getId().getTag("gen_ai.token.type") + "=" + (long) counter.count())
                .collect(Collectors.joining(", "));
        return usage.isEmpty() ? "not reported" : usage;
    }

    private String installedModels() throws InterruptedException {
        try {
            return get("/api/tags");
        } catch (IOException exception) {
            return null;
        }
    }

    private String get(String path) throws IOException, InterruptedException {
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {
            var request = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(5)).build();
            return client.send(request, HttpResponse.BodyHandlers.ofString()).body();
        }
    }

    private static String environment(String name, String defaultValue) {
        var value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}

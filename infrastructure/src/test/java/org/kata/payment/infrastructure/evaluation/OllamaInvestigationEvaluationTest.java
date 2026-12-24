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

    private static final boolean COMPARE = Boolean.getBoolean("ai.compare");
    private static final Path REPORT = Path.of("build", "reports", "ai-eval",
            COMPARE ? "comparison.md" : "report.md");

    private final String baseUrl = environment("OLLAMA_BASE_URL", "http://127.0.0.1:11434");
    private final String model = environment("OLLAMA_CHAT_MODEL", "qwen3:8b");
    private final String cloud = environment("OLLAMA_CLOUD_MODEL", "");
    private final int repeats = Integer.parseInt(environment("AI_EVAL_REPEATS", "3"));

    @Test
    void evaluatesTheRealModelAgainstTheGoldenSet() throws IOException, InterruptedException {
        if (COMPARE && (cloud.isBlank() || cloud.equals(model) || !baseUrl.equals("http://127.0.0.1:11434"))) {
            write("Status: SKIPPED (configure a separate cloud model on the local daemon).");
            abort("Comparison requires a local gateway and two models");
        }
        var installedModels = installedModels();
        if (installedModels == null || !installedModels.contains("\"" + model + "\"")
                || (COMPARE && !installedModels.contains("\"" + cloud + "\""))) {
            var reason = installedModels == null ? "Ollama is unreachable" : "model is not installed";
            write("Status: SKIPPED (" + reason + "). No metric was measured.\n");
            abort("Real-model evaluation skipped: " + reason);
        }

        var header = "Status: EXECUTED\n\nOllama: " + get("/api/version") + "\nRepeats per fixture: " + repeats;
        var local = measure("ai-ollama", model);
        var body = "\n\n## Local " + model + "\n\n" + local.markdown();
        var passed = local.report().meetsDemoGates();
        if (COMPARE) {
            var remote = measure("ai-cloud", cloud);
            body = "\n\n" + compare(local.report(), remote.report()) + body
                    + "\n\n## Cloud " + cloud + "\n\n" + remote.markdown();
            passed &= remote.report().meetsDemoGates();
        }
        write(header + body);
        assertTrue(passed, "Demo gates were not met, see " + REPORT.toAbsolutePath());
    }

    static String compare(EvaluationHarness.Report local, EvaluationHarness.Report cloud) {
        return """
                | Profile | p50 ms | p95 ms | Expected assessment | Expected source | Valid output |
                |---|---:|---:|---:|---:|---:|
                | Local | %d | %d | %.3f | %.3f | %.3f |
                | Cloud | %d | %d | %.3f | %.3f | %.3f |
                """.formatted(local.p50Millis(), local.p95Millis(), local.assessmentAccuracy(), local.claimSupport(),
                local.parseValidity(), cloud.p50Millis(), cloud.p95Millis(), cloud.assessmentAccuracy(),
                cloud.claimSupport(), cloud.parseValidity());
    }

    private record Measurement(EvaluationHarness.Report report, String tokens) {
        String markdown() {
            return "Tokens: " + tokens + "\n\n" + report.toMarkdown();
        }
    }

    private Measurement measure(String profile, String model) {
        try (var application = new SpringApplicationBuilder(PaymentApplication.class)
                .profiles(profile)
                .run("--server.port=0", "--spring.ai.ollama.base-url=" + baseUrl,
                        "--spring.ai.ollama.chat.options.model=" + model)) {
            var report = EvaluationHarness.run(application.getBean(InvestigatePayment.class),
                    application.getBean(PaymentRepository.class), EvaluationHarness.fixtures(), repeats);

            return new Measurement(report, tokens(application.getBean(MeterRegistry.class)));
        }
    }

    private void write(String body) throws IOException {
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, "# Payment investigator evaluation\n\nDate: " + OffsetDateTime.now()
                + "\nProvider: Ollama\nModel: " + model + "\nPrompt: investigation-system-v2\nFixtures: "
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

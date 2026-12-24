package org.kata.payment.infrastructure;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.model.*;
import org.kata.payment.domain.usecase.ReadPayment;
import org.kata.payment.domain.usecase.investigation.*;
import org.kata.payment.infrastructure.config.AiInvestigationConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ExtensionsTest {
    @Test
    void cloudProfileUsesExplicitModelOnLoopback() {
        new ApplicationContextRunner()
                .withInitializer(new org.springframework.boot.test.context.ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=ai-cloud", "OLLAMA_CLOUD_MODEL=example-cloud")
                .run(context -> {
                    var env = context.getEnvironment();
                    assertThat(env.getProperty("spring.ai.ollama.chat.options.model")).isEqualTo("example-cloud");
                    assertThat(env.getProperty("spring.ai.model.chat")).isEqualTo("ollama");
                    assertThat(env.getProperty("server.address")).isEqualTo("127.0.0.1");
                });
    }

    @Test
    void mcpProfileRequiresAnExplicitPaymentScope() {
        new ApplicationContextRunner()
                .withInitializer(new org.springframework.boot.test.context.ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=ai-mcp", "MCP_PAYMENT_ID=1")
                .run(context -> assertThat(context.getEnvironment().getProperty("app.ai.mcp.payment-id"))
                        .isEqualTo("1"));
    }

    private final ReadPayment reader = mock(ReadPayment.class);
    private final InvestigationModel model = mock(InvestigationModel.class);
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> context.getBeanFactory().setConversionService(
                    new org.springframework.boot.convert.ApplicationConversionService()))
            .withUserConfiguration(AiInvestigationConfiguration.class)
            .withBean(ReadPayment.class, () -> reader)
            .withBean(InvestigationModel.class, () -> model)
            .withPropertyValues("app.ai.enabled=true", "server.address=127.0.0.1");

    @Test
    void syntheticEvidenceIsOrderedDeduplicatedAndScoped() {
        when(model.answer(any())).thenReturn(new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE,
                "Unknown cause.", List.of(), List.of(), List.of()));
        for (String id : List.of("1", "2")) {
            when(reader.execute(new PaymentId(id))).thenReturn(Payment.builder().id(new PaymentId(id))
                    .paymentType(Payment.PaymentType.PAYPAL).status(Payment.PaymentStatus.NEW)
                    .items(List.of(new Item("item", new Money(2), 1))).build());
        }
        runner.withPropertyValues("app.ai.synthetic-payment-id=1").run(context -> {
            var service = context.getBean(InvestigatePayment.class);
            var result = service.execute(new InvestigationRequest("1", "History?"));
            assertThat(result.facts()).extracting(Fact::statement).filteredOn(s -> s.startsWith("Simulated"))
                    .containsExactly("Simulated provider response: ACCEPTED.", "Simulated reconciliation: PENDING.");
            assertThat(result.status()).isEqualTo(Payment.PaymentStatus.NEW);
            assertThat(service.execute(new InvestigationRequest("2", "History?")).facts())
                    .extracting(Fact::statement).contains("Event history and provider response are unavailable for this payment.");
        });
    }

    @Test
    void persistentRetrievalDoesNotRequirePaymentDatabaseOrLiveEmbeddingsAtStartup() {
        runner.withPropertyValues("app.ai.rag.mode=pgvector", "app.ai.rag.jdbc-url=jdbc:postgresql://localhost/runbooks",
                        "app.ai.rag.password=test")
                .withBean(org.springframework.ai.embedding.EmbeddingModel.class,
                        () -> mock(org.springframework.ai.embedding.EmbeddingModel.class))
                .run(context -> assertThat(context).hasSingleBean(RunbookSearch.class));
    }
}

package org.kata.payment.infrastructure.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.kata.payment.domain.usecase.ReadPayment;
import org.kata.payment.domain.usecase.investigation.InvestigatePayment;
import org.kata.payment.domain.usecase.investigation.InvestigationModel;
import org.kata.payment.domain.usecase.investigation.InvestigationUnavailable;
import org.kata.payment.domain.usecase.investigation.RunbookSearch;
import org.kata.payment.infrastructure.adapter.out.ai.LexicalRunbookSearch;
import org.kata.payment.infrastructure.adapter.out.ai.RunbookCorpus;
import org.kata.payment.infrastructure.adapter.out.ai.SyntheticHistory;
import org.kata.payment.infrastructure.adapter.out.ai.PgRunbooks;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.kata.payment.infrastructure.adapter.out.ai.SpringAiInvestigationModel;
import org.kata.payment.infrastructure.adapter.out.ai.VectorStoreRunbookSearch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.ai.enabled", havingValue = "true")
public class AiInvestigationConfiguration {

    private static final Logger LOGGER = LoggerFactory.getLogger(AiInvestigationConfiguration.class);

    @Bean
    public RunbookCorpus runbookCorpus() {
        return RunbookCorpus.fromClasspath();
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.rag.mode", havingValue = "lexical", matchIfMissing = true)
    public RunbookSearch lexicalRunbookSearch(RunbookCorpus corpus, @Value("${app.ai.rag.top-k:4}") int topK) {
        return new LexicalRunbookSearch(corpus, topK);
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.rag.mode", havingValue = "vector")
    public VectorStoreRunbookSearch vectorRunbookSearch(RunbookCorpus corpus, EmbeddingModel embeddingModel,
                                                        @Value("${app.ai.rag.top-k:4}") int topK) {
        return new VectorStoreRunbookSearch(corpus, SimpleVectorStore.builder(embeddingModel).build(), topK);
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.rag.mode", havingValue = "vector")
    public ApplicationRunner runbookIndexBootstrap(VectorStoreRunbookSearch search) {
        return arguments -> {
            try {
                search.index();
            } catch (RuntimeException exception) {
                LOGGER.warn("Runbook indexing failed; it will be attempted again on the first search");
            }
        };
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.rag.mode", havingValue = "pgvector")
    public PgRunbooks pgRunbooks(RunbookCorpus corpus, EmbeddingModel embeddings,
                                  @Value("${app.ai.rag.jdbc-url}") String url,
                                  @Value("${app.ai.rag.password}") String password,
                                  @Value("${spring.ai.ollama.embedding.options.model:nomic-embed-text}") String model,
                                  @Value("${app.ai.rag.top-k:4}") int topK) {
        return new PgRunbooks(corpus, embeddings, new DriverManagerDataSource(url, "runbooks", password), model, topK);
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.rag.reindex", havingValue = "true")
    public ApplicationRunner reindexRunbooks(PgRunbooks runbooks) {
        return args -> runbooks.reindex();
    }

    @Bean
    public InvestigatePayment investigatePayment(ReadPayment readPayment,
                                                 ObjectProvider<InvestigationModel> investigationModel,
                                                 RunbookSearch runbookSearch,
                                                 @Value("${app.ai.synthetic-payment-id:}") String syntheticPaymentId,
                                                 @Value("${app.ai.request-timeout:20s}") Duration requestTimeout) {
        return new InvestigatePayment(readPayment, investigationModel.getIfAvailable(() -> context -> {
            throw new InvestigationUnavailable();
        }), runbookSearch, requestTimeout, SyntheticHistory.demo(syntheticPaymentId));
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "ollama")
    public InvestigationModel investigationModel(
            ChatClient.Builder chatClientBuilder,
            ObjectMapper objectMapper,
            @Value("classpath:prompts/investigation-system-v2.st") Resource systemPrompt,
            MeterRegistry meterRegistry,
            @Value("${app.ai.max-concurrency:2}") int maxConcurrency,
            @Value("${app.ai.max-tool-calls:5}") int maxToolCalls) {
        return new SpringAiInvestigationModel(chatClientBuilder, objectMapper, systemPrompt,
                meterRegistry, maxConcurrency, maxToolCalls);
    }
}

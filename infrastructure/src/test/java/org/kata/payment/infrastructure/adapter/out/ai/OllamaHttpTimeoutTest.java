package org.kata.payment.infrastructure.adapter.out.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

@SpringBootTest(properties = {
        "app.ai.request-timeout=1s",
        "OLLAMA_CHAT_MODEL=stub-model",
        "OLLAMA_EMBEDDING_MODEL=stub-embedding"
})
@ActiveProfiles("ai-ollama")
class OllamaHttpTimeoutTest {

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final HttpServer SERVER = startUnresponsiveServer();

    @Autowired
    private EmbeddingModel embeddingModel;

    @DynamicPropertySource
    static void registerOllamaUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.ollama.base-url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        SERVER.stop(0);
        EXECUTOR.shutdownNow();
    }

    @Test
    void embeddingCallsUsedByVectorRetrievalHaveABoundedDuration() {
        assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> assertThrows(RuntimeException.class, () -> embeddingModel.embed("capture rules")));
    }

    private static HttpServer startUnresponsiveServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                try {
                    TimeUnit.SECONDS.sleep(30);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
                exchange.close();
            });
            server.setExecutor(EXECUTOR);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}

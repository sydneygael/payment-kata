package org.kata.payment.infrastructure.adapter.out.ai;

import io.micrometer.core.instrument.MeterRegistry;
import org.kata.payment.domain.usecase.investigation.InvestigationContext;
import org.kata.payment.domain.usecase.investigation.InvestigationModel;
import org.kata.payment.domain.usecase.investigation.InvestigationTimeout;
import org.kata.payment.domain.usecase.investigation.InvestigationUnavailable;
import org.kata.payment.domain.usecase.investigation.InvalidModelResponse;
import org.kata.payment.domain.usecase.investigation.ModelAnswer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.core.io.Resource;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

public class SpringAiInvestigationModel implements InvestigationModel, AutoCloseable {

    private final ChatClient chatClient;
    private final ObjectMapper objectMapper;
    private final String systemPrompt;
    private final MeterRegistry meterRegistry;
    private final int maxToolCalls;
    private final Semaphore permits;
    private final ExecutorService executor;

    public SpringAiInvestigationModel(ChatClient.Builder chatClientBuilder, ObjectMapper objectMapper,
                                      Resource systemPrompt, MeterRegistry meterRegistry,
                                      int maxConcurrency, int maxToolCalls) {
        this.chatClient = chatClientBuilder.build();
        this.objectMapper = objectMapper;
        this.systemPrompt = readPrompt(systemPrompt);
        this.meterRegistry = meterRegistry;
        this.maxToolCalls = maxToolCalls;
        this.permits = new Semaphore(maxConcurrency, true);
        this.executor = Executors.newFixedThreadPool(maxConcurrency, Thread.ofPlatform()
                .name("payment-ai-investigation-", 0).daemon(true).factory());
    }

    @Override
    public ModelAnswer answer(InvestigationContext context) {
        if (context.deadline().remaining().isZero()) {
            throw new InvestigationTimeout();
        }
        if (!permits.tryAcquire()) {
            throw new InvestigationUnavailable();
        }
        var started = new AtomicBoolean();
        var released = new AtomicBoolean();
        Runnable releasePermit = () -> {
            if (released.compareAndSet(false, true)) {
                permits.release();
            }
        };
        Future<ModelAnswer> future = executor.submit(() -> {
            started.set(true);
            try {
                return callModel(context);
            } finally {
                releasePermit.run();
            }
        });
        try {
            return future.get(context.deadline().remaining().toNanos(), TimeUnit.NANOSECONDS);
        } catch (TimeoutException exception) {
            future.cancel(true);
            if (!started.get()) {
                releasePermit.run();
            }
            throw new InvestigationTimeout();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            if (!started.get()) {
                releasePermit.run();
            }
            throw new InvestigationUnavailable();
        } catch (ExecutionException exception) {
            throw mapFailure(exception.getCause());
        }
    }

    private ModelAnswer callModel(InvestigationContext context) {
        var userPayload = objectMapper.writeValueAsString(Map.of(
                "question", context.question(),
                "simulatedHistory", context.history(),
                "previousTurns", context.previousTurns(),
                "paymentSnapshot", context.snapshot(),
                "allowedTransitions", context.allowedTransitions(),
                "runbookPassages", context.passages().stream().map(passage -> Map.of(
                        "sourceId", passage.sourceId(),
                        "title", passage.title(),
                        "section", passage.section(),
                        "version", passage.version(),
                        "content", passage.content())).toList()));
        return chatClient.prompt()
                .system(systemPrompt)
                .user(userPayload)
                .tools(new InvestigationTools(context, maxToolCalls, meterRegistry))
                .call()
                .entity(ModelAnswer.class);
    }

    private static RuntimeException mapFailure(Throwable failure) {
        if (hasCause(failure, SocketTimeoutException.class)
                || failure.getClass().getSimpleName().toLowerCase().contains("timeout")) {
            return new InvestigationTimeout();
        }
        if (hasCause(failure, TransientAiException.class) || hasCause(failure, NonTransientAiException.class)
                || hasCause(failure, RestClientException.class) || hasCause(failure, IOException.class)) {
            return new InvestigationUnavailable();
        }
        return new InvalidModelResponse();
    }

    private static boolean hasCause(Throwable failure, Class<? extends Throwable> type) {
        return findCause(failure, type) != null;
    }

    private static <T extends Throwable> T findCause(Throwable failure, Class<T> type) {
        var current = failure;
        while (current != null) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return null;
    }

    private static String readPrompt(Resource resource) {
        try (var input = resource.getInputStream()) {
            return new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load investigation system prompt", exception);
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}

package org.kata.payment.infrastructure.adapter.in.rest;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.usecase.investigation.*;

import java.time.*;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatSessionsTest {
    private final Clock clock = mock(Clock.class);
    private final ChatSessions sessions = new ChatSessions(clock, Duration.ofMinutes(5));
    private final UUID id = UUID.randomUUID();
    private final InvestigationRequest request = new InvestigationRequest("1", "Why?");
    private final InvestigationResult result = mock(InvestigationResult.class);

    @Test
    void isolatesUsersPaymentsAndSessionsExpiresAndResets() {
        when(clock.instant()).thenReturn(Instant.EPOCH);
        when(result.summary()).thenReturn("Unknown.");
        fresh("alice", id, request);
        fresh("bob", id, request);
        fresh("alice", id, new InvestigationRequest("2", "Why?"));
        fresh("alice", UUID.randomUUID(), request);
        sessions.run("alice", id, request, turns -> {
            assertThat(turns).containsExactly(new InvestigationContext.Turn("Why?", "Unknown."));
            return result;
        });
        sessions.reset("alice", id, "1");
        fresh("alice", id, request);
        when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(300));
        fresh("alice", id, request);
    }

    @Test
    void overlappingCallIsRejectedAndResetDiscardsInflightResult() throws Exception {
        when(clock.instant()).thenReturn(Instant.EPOCH);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var task = pool.submit(() -> sessions.run("alice", id, request, turns -> {
                entered.countDown();
                try {
                    assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
                return result;
            }));
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> fresh("alice", id, request)).isInstanceOf(InvestigationUnavailable.class);
            fresh("bob", id, request);
            sessions.reset("alice", id, "1");
            release.countDown();
            task.get();
            fresh("alice", id, request);
        }
    }

    private void fresh(String caller, UUID session, InvestigationRequest input) {
        sessions.run(caller, session, input, turns -> {
            assertThat(turns).isEmpty();
            return result;
        });
    }
}

package org.kata.payment.infrastructure.adapter.in.rest;

import org.kata.payment.domain.usecase.investigation.InvestigationContext.Turn;
import org.kata.payment.domain.usecase.investigation.InvestigationRequest;
import org.kata.payment.domain.usecase.investigation.InvestigationResult;
import org.kata.payment.domain.usecase.investigation.InvestigationUnavailable;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

final class ChatSessions {
    private record Key(String caller, UUID session, String payment) {}

    private static final class Conversation {
        final List<Turn> turns = new ArrayList<>();
        Instant expires;
        boolean busy;
    }

    private final Map<Key, Conversation> sessions = new HashMap<>();
    private final Clock clock;
    private final Duration ttl;

    ChatSessions(Clock clock, Duration ttl) {
        this.clock = clock;
        this.ttl = ttl;
    }

    InvestigationResult run(String caller, UUID session, InvestigationRequest request,
                            Function<List<Turn>, InvestigationResult> investigate) {
        var key = new Key(caller, session, request.paymentId());
        var conversation = reserve(key);
        try {
            var result = investigate.apply(List.copyOf(conversation.turns));
            conversation.turns.add(new Turn(request.question(), result.summary()));
            if (conversation.turns.size() > 3) {
                conversation.turns.removeFirst();
            }
            return result;
        } finally {
            synchronized (this) {
                conversation.busy = false;
                if (conversation.turns.isEmpty()) {
                    sessions.remove(key, conversation);
                } else {
                    conversation.expires = clock.instant().plus(ttl);
                }
            }
        }
    }

    private synchronized Conversation reserve(Key key) {
        var now = clock.instant();
        sessions.values().removeIf(c -> !c.busy && !now.isBefore(c.expires));
        if (sessions.size() >= 256 && !sessions.containsKey(key)) {
            throw new InvestigationUnavailable();
        }
        var conversation = sessions.computeIfAbsent(key, ignored -> new Conversation());
        if (conversation.busy) {
            throw new InvestigationUnavailable();
        }
        conversation.busy = true;
        return conversation;
    }

    synchronized void reset(String caller, UUID session, String payment) {
        sessions.remove(new Key(caller, session, payment));
    }
}

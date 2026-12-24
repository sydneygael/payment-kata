package org.kata.payment.infrastructure.adapter.out.ai;

import org.kata.payment.domain.usecase.investigation.Fact;
import org.kata.payment.domain.usecase.investigation.PaymentHistory;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SyntheticHistory implements PaymentHistory {
    public record Event(String id, String paymentId, Instant time, String observation) {}

    private final Map<String, Event> events = new HashMap<>();

    public SyntheticHistory(List<Event> fixtures) {
        for (var event : fixtures) {
            var previous = events.putIfAbsent(event.id(), event);
            if (previous != null && !previous.equals(event)) {
                throw new IllegalArgumentException("Conflicting synthetic event ID");
            }
        }
    }

    public static PaymentHistory demo(String paymentId) {
        if (paymentId.isBlank()) {
            return id -> List.of();
        }
        var response = new Event("response-1", paymentId, Instant.parse("2026-01-01T10:00:00Z"),
                "provider response: ACCEPTED.");
        var reconciliation = new Event("check-1", paymentId, Instant.parse("2026-01-01T10:01:00Z"),
                "reconciliation: PENDING.");
        return new SyntheticHistory(List.of(reconciliation, response, response));
    }

    @Override
    public List<Fact> forPayment(String paymentId) {
        return events.values().stream().filter(event -> paymentId.equals(event.paymentId()))
                .sorted(Comparator.comparing(Event::time).thenComparing(Event::id))
                .map(event -> new Fact("Simulated " + event.observation(), "synthetic:" + event.id()))
                .toList();
    }
}

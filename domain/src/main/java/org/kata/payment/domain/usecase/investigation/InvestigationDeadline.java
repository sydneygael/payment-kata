package org.kata.payment.domain.usecase.investigation;

import java.time.Duration;

public record InvestigationDeadline(long expiresAtNanos) {

    public static InvestigationDeadline after(Duration budget) {
        return new InvestigationDeadline(System.nanoTime() + budget.toNanos());
    }

    public Duration remaining() {
        return Duration.ofNanos(Math.max(0, expiresAtNanos - System.nanoTime()));
    }
}

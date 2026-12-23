package org.kata.payment.domain.usecase.investigation;

import java.util.List;

public record Hypothesis(String statement, List<String> sourceIds) {
    public Hypothesis {
        if (sourceIds != null) {
            sourceIds = List.copyOf(sourceIds);
        }
    }
}
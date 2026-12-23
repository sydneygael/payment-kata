package org.kata.payment.domain.usecase.investigation;

import java.util.List;

public record ModelAnswer(
        Assessment assessment,
        String summary,
        List<Hypothesis> hypotheses,
        List<String> recommendedChecks,
        List<String> citationSourceIds) {

    public ModelAnswer {
        if (hypotheses != null) {
            hypotheses = List.copyOf(hypotheses);
        }
        if (recommendedChecks != null) {
            recommendedChecks = List.copyOf(recommendedChecks);
        }
        if (citationSourceIds != null) {
            citationSourceIds = List.copyOf(citationSourceIds);
        }
    }
}
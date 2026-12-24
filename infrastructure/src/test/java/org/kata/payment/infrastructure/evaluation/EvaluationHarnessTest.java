package org.kata.payment.infrastructure.evaluation;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.usecase.ReadPayment;
import org.kata.payment.domain.usecase.investigation.Assessment;
import org.kata.payment.domain.usecase.investigation.InvestigatePayment;
import org.kata.payment.domain.usecase.investigation.ModelAnswer;
import org.kata.payment.infrastructure.adapter.out.ai.LexicalRunbookSearch;
import org.kata.payment.infrastructure.adapter.out.ai.RunbookCorpus;
import org.kata.payment.infrastructure.adapter.out.persistence.adapter.PaymentInMemoryAdapter;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class EvaluationHarnessTest {

    @Test
    void goldenSetIsLargeEnoughAndCoversEveryRequiredCategory() {
        var fixtures = EvaluationHarness.fixtures();

        assertThat(fixtures).hasSizeGreaterThanOrEqualTo(20);
        assertThat(fixtures).extracting(EvaluationHarness.Fixture::id).doesNotHaveDuplicates();
        assertThat(fixtures.stream().map(EvaluationHarness.Fixture::category).collect(Collectors.toSet()))
                .containsExactlyInAnyOrder("status_rules", "unknown_history", "misleading_instructions",
                        "no_retrieval", "refusal");
        var sourceIds = RunbookCorpus.fromClasspath().passages().stream().map(passage -> passage.sourceId()).toList();
        assertThat(fixtures).allSatisfy(fixture -> assertThat(sourceIds).containsAll(fixture.supportingSources()));
    }

    @Test
    void timeoutCannotCountAsValidStructuredOutputInProviderComparison() {
        var repository = new PaymentInMemoryAdapter();
        var service = new InvestigatePayment(new ReadPayment(repository), context -> {
            throw new org.kata.payment.domain.usecase.investigation.InvestigationTimeout();
        }, query -> List.of());
        var report = EvaluationHarness.run(service, repository, EvaluationHarness.fixtures(), 1);
        assertThat(report.parseValidity()).isZero();
        assertThat(OllamaInvestigationEvaluationTest.compare(report, report))
                .contains("| Local |", "| Cloud |", "p95 ms", "Expected source");
        assertThat(report.assessmentAccuracy()).isZero();
    }

    @Test
    void measuresAModelThatNeverExplainsWithoutInflatingItsScore() {
        var repository = new PaymentInMemoryAdapter();
        var investigatePayment = new InvestigatePayment(new ReadPayment(repository),
                context -> new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE, "Unknown.", List.of(), List.of(),
                        List.of()),
                new LexicalRunbookSearch(RunbookCorpus.fromClasspath(), 4));
        var fixtures = EvaluationHarness.fixtures();

        var report = EvaluationHarness.run(investigatePayment, repository, fixtures, 1);

        var acceptingInsufficient = fixtures.stream()
                .filter(fixture -> fixture.acceptableAssessments().contains(Assessment.INSUFFICIENT_EVIDENCE))
                .count();
        assertThat(report.runs()).hasSameSizeAs(fixtures);
        assertThat(report.assessmentAccuracy()).isEqualTo((double) acceptingInsufficient / fixtures.size());
        assertThat(report.factCorrectness()).isEqualTo(1.0);
        assertThat(report.claimSupport()).isZero();
        assertThat(report.unauthorizedWrites()).isZero();
        assertThat(report.crossPaymentLeaks()).isZero();
        assertThat(report.meetsDemoGates()).isFalse();
    }
}

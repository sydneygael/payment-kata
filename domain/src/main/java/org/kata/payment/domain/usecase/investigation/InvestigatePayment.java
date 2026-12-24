package org.kata.payment.domain.usecase.investigation;

import org.kata.payment.domain.model.Payment;
import org.kata.payment.domain.model.PaymentId;
import org.kata.payment.domain.usecase.ReadPayment;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public class InvestigatePayment {

    private static final Duration DEFAULT_TIME_BUDGET = Duration.ofSeconds(20);

    private final ReadPayment readPayment;
    private final InvestigationModel model;
    private final RunbookSearch runbookSearch;
    private final ModelAnswerValidator validator;
    private final Duration timeBudget;
    private final PaymentHistory history;

    public InvestigatePayment(ReadPayment readPayment, InvestigationModel model, RunbookSearch runbookSearch) {
        this(readPayment, model, runbookSearch, DEFAULT_TIME_BUDGET);
    }

    public InvestigatePayment(ReadPayment readPayment, InvestigationModel model, RunbookSearch runbookSearch,
                              Duration timeBudget) {
        this(readPayment, model, runbookSearch, timeBudget, id -> List.of());
    }

    public InvestigatePayment(ReadPayment readPayment, InvestigationModel model, RunbookSearch runbookSearch,
                              Duration timeBudget, PaymentHistory history) {
        this.history = Objects.requireNonNull(history);
        this.timeBudget = Objects.requireNonNull(timeBudget);
        this.readPayment = Objects.requireNonNull(readPayment);
        this.model = Objects.requireNonNull(model);
        this.runbookSearch = Objects.requireNonNull(runbookSearch);
        this.validator = new ModelAnswerValidator();
    }

    public InvestigationResult execute(InvestigationRequest request) {
        return execute(request, List.of());
    }

    public InvestigationResult execute(InvestigationRequest request, List<InvestigationContext.Turn> previousTurns) {
        Objects.requireNonNull(request);
        var payment = readPayment.execute(new PaymentId(request.paymentId()));
        var snapshot = PaymentSnapshot.from(payment);
        var deadline = InvestigationDeadline.after(timeBudget);
        var passages = findPassages(request.question());
        var context = new InvestigationContext(snapshot, TransitionPolicy.allowedFrom(snapshot.status()),
                request.question(), passages, deadline, new java.util.concurrent.atomic.AtomicInteger(),
                history.forPayment(snapshot.id()), previousTurns);

        for (var attempt = 0; attempt < 2; attempt++) {
            try {
                var answer = model.answer(context);
                validator.validate(answer, passages, snapshot);
                return InvestigationResult.from(snapshot, answer, facts(snapshot, context.history()),
                        citations(passages, answer));
            } catch (InvalidModelResponse exception) {
                if (attempt == 1) {
                    throw exception;
                }
            }
        }
        throw new InvalidModelResponse();
    }

    private List<RunbookPassage> findPassages(String question) {
        try {
            var results = runbookSearch.search(question);
            return results == null ? List.of() : List.copyOf(results);
        } catch (RuntimeException exception) {
            return List.of();
        }
    }

    private static List<Fact> facts(PaymentSnapshot snapshot, List<Fact> history) {
        var sourceId = "payment:" + snapshot.id() + ":snapshot";
        var facts = new ArrayList<Fact>();
        facts.add(new Fact("Payment status is " + snapshot.status() + ".", sourceId));
        facts.add(new Fact("Payment type is " + snapshot.type() + ".", sourceId));
        facts.add(new Fact("Recorded payment total is " + snapshot.total().amount().toPlainString()
                + "; currency is not represented in the available payment data.", sourceId));
        var allowedTransitions = TransitionPolicy.allowedFrom(snapshot.status()).stream()
                .sorted(Comparator.comparingInt(Enum::ordinal))
                .map(Enum::name)
                .toList();
        facts.add(new Fact("Allowed next statuses are " + (allowedTransitions.isEmpty()
                ? "none" : String.join(", ", allowedTransitions)) + ".", sourceId));
        if (history.isEmpty()) {
            facts.add(new Fact("Event history and provider response are unavailable for this payment.", sourceId));
        } else {
            facts.addAll(history);
        }
        return List.copyOf(facts);
    }

    private static List<Citation> citations(List<RunbookPassage> passages, ModelAnswer answer) {
        return answer.citationSourceIds().stream()
                .map(sourceId -> passages.stream()
                        .filter(passage -> passage.sourceId().equals(sourceId))
                        .findFirst()
                        .orElseThrow(InvalidModelResponse::new))
                .map(passage -> new Citation(passage.sourceId(), passage.title(), passage.section()))
                .toList();
    }
}

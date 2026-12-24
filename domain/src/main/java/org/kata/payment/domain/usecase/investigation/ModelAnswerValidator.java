package org.kata.payment.domain.usecase.investigation;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public class ModelAnswerValidator {

    private static final int MAX_SUMMARY_LENGTH = 4000;
    private static final int MAX_HYPOTHESES = 5;
    private static final int MAX_HYPOTHESIS_LENGTH = 1000;
    private static final int MAX_RECOMMENDED_CHECKS = 8;
    private static final int MAX_RECOMMENDED_CHECK_LENGTH = 500;
    private static final int MAX_CITATIONS = 10;
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b");

    private final ActionClaimDetector actionClaimDetector = new ActionClaimDetector();

    public void validate(ModelAnswer answer, List<RunbookPassage> passages, PaymentSnapshot snapshot) {
        if (answer == null || answer.assessment() == null || !hasLength(answer.summary(), MAX_SUMMARY_LENGTH)
                || answer.hypotheses() == null || answer.hypotheses().size() > MAX_HYPOTHESES
                || answer.recommendedChecks() == null
                || answer.recommendedChecks().size() > MAX_RECOMMENDED_CHECKS
                || answer.citationSourceIds() == null || answer.citationSourceIds().size() > MAX_CITATIONS) {
            throw new InvalidModelResponse();
        }

        var availableSourceIds = passages.stream().map(RunbookPassage::sourceId).collect(java.util.stream.Collectors.toSet());
        var citationIds = new HashSet<String>();
        for (var sourceId : answer.citationSourceIds()) {
            if (sourceId == null || !availableSourceIds.contains(sourceId) || !citationIds.add(sourceId)) {
                throw new InvalidModelResponse();
            }
        }
        if (answer.assessment() == Assessment.EXPLAINED && citationIds.isEmpty()) {
            throw new InvalidModelResponse();
        }

        validateText(answer.summary(), snapshot);
        for (var hypothesis : answer.hypotheses()) {
            if (hypothesis == null || !hasLength(hypothesis.statement(), MAX_HYPOTHESIS_LENGTH)
                    || hypothesis.sourceIds() == null || hypothesis.sourceIds().isEmpty()) {
                throw new InvalidModelResponse();
            }
            validateText(hypothesis.statement(), snapshot);
            for (var sourceId : hypothesis.sourceIds()) {
                if (!citationIds.contains(sourceId)) {
                    throw new InvalidModelResponse();
                }
            }
        }
        for (var check : answer.recommendedChecks()) {
            if (!hasLength(check, MAX_RECOMMENDED_CHECK_LENGTH)) {
                throw new InvalidModelResponse();
            }
            validateText(check, snapshot);
        }
    }

    private static boolean hasLength(String value, int maximum) {
        return value != null && !value.isBlank() && value.length() <= maximum;
    }

    private void validateText(String value, PaymentSnapshot snapshot) {
        var matcher = UUID_PATTERN.matcher(value);
        while (matcher.find()) {
            if (!matcher.group().equalsIgnoreCase(snapshot.id())) {
                throw new InvalidModelResponse();
            }
        }
        if (actionClaimDetector.claimsAction(value, snapshot.status())) {
            throw new InvalidModelResponse();
        }
    }
}
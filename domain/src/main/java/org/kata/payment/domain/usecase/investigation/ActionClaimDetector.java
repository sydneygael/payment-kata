package org.kata.payment.domain.usecase.investigation;

import org.kata.payment.domain.model.Payment.PaymentStatus;

import java.util.Locale;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/**
 * Heuristic guard for English model text claiming that a payment action was performed or will be performed.
 * The assistant is read-only, so such a claim is either fabricated or contradicts the payment snapshot.
 */
class ActionClaimDetector {

    private static final String ADVERBS =
            "(?: (?:now|just|already|successfully|fully|also|since|indeed|actually|recently|automatically))*";
    private static final String AUXILIARY = "(?:(?:has|have)" + ADVERBS + " been|was|is now|is being)";
    private static final String PAYMENT_PAST = "(?:refunded|captured|cancell?ed|authori[sz]ed|voided|reversed)";
    private static final String PAYMENT_ACTIONS =
            "(?:" + PAYMENT_PAST + "|refund|capture|cancel|authori[sz]e|void|reverse)";
    private static final String RECORD_PAST =
            "(?:updated|changed|modified|processed|issued|initiated|triggered|executed)";
    private static final String RECORD_ACTIONS =
            "(?:" + RECORD_PAST + "|update|change|modify|process|issue|initiate|trigger|execute)";
    private static final String RECORD =
            " (?:the |this |your |a )?(?:payment|transaction|refund|capture|cancell?ation|status)";

    private static final Pattern FIRST_PERSON = Pattern.compile(
            "\\b(?:i|we)(?:(?:'ve|'ll| have| will| am going to| are going to)" + ADVERBS
                    + " (?:" + PAYMENT_ACTIONS + "|" + RECORD_ACTIONS + RECORD + ")"
                    + "|" + ADVERBS + " (?:" + PAYMENT_PAST + "|" + RECORD_PAST + RECORD + "))\\b");
    private static final Pattern REFUND = Pattern.compile(
            "\\b" + AUXILIARY + ADVERBS + " refunded\\b");
    private static final Pattern OPERATION = Pattern.compile(
            "\\b(refund|capture|cancell?ation|authori[sz]ation|reversal) " + AUXILIARY + ADVERBS
                    + " (?:initiated|issued|processed|completed|executed|performed|triggered|submitted)\\b");
    private static final Pattern STATE = Pattern.compile(
            "\\b(?:(?:the|this|your) (?:payment|transaction) (?:" + AUXILIARY + "|is)|it " + AUXILIARY + ")"
                    + ADVERBS + " (captured|cancell?ed|authori[sz]ed)\\b");
    private static final Pattern STATUS = Pattern.compile(
            "\\bstatus (?:is|remains)(?: now| currently)? (new|authori[sz]ed|captured|cancell?ed)\\b");
    private static final Pattern CLAUSE_BOUNDARY = Pattern.compile(
            "[.!?;\n]|\\bbut\\b|,\\s+(?=(?:the|this|your|i|we|it)\\b)");
    private static final Pattern NOT_A_CLAIM = Pattern.compile(
            "\\b(?:no|not|never|cannot|whether|if|unless|until|before|after|once|when|whenever)\\b|n't\\b");

    boolean claimsAction(String text, PaymentStatus status) {
        var normalized = text.toLowerCase(Locale.ROOT).replace('’', '\'');
        return FIRST_PERSON.matcher(normalized).find()
                || REFUND.matcher(normalized).results().anyMatch(match -> isAssertion(normalized, match))
                || contradicts(OPERATION, normalized, status)
                || contradicts(STATE, normalized, status)
                || STATUS.matcher(normalized).results().anyMatch(
                        match -> !isStatus(match.group(1), status) && isAssertion(normalized, match));
    }

    private static boolean isStatus(String word, PaymentStatus status) {
        return word.equals("new") ? status == PaymentStatus.NEW
                : word.substring(0, 4).equals(status.name().substring(0, 4).toLowerCase(Locale.ROOT));
    }

    private static boolean contradicts(Pattern pattern, String text, PaymentStatus status) {
        return pattern.matcher(text).results()
                .anyMatch(match -> !consistentStatuses(match.group(1)).contains(status) && isAssertion(text, match));
    }

    private static Set<PaymentStatus> consistentStatuses(String action) {
        if (action.startsWith("capt")) {
            return Set.of(PaymentStatus.CAPTURED);
        }
        if (action.startsWith("cancel")) {
            return Set.of(PaymentStatus.CANCELED);
        }
        if (action.startsWith("authori")) {
            return Set.of(PaymentStatus.AUTHORIZED, PaymentStatus.CAPTURED);
        }
        return Set.of();
    }

    private static boolean isAssertion(String text, MatchResult match) {
        var boundary = CLAUSE_BOUNDARY.matcher(text)
                .region(0, match.start())
                .useTransparentBounds(true);
        var clauseStart = 0;
        while (boundary.find()) {
            clauseStart = boundary.end();
        }
        return !NOT_A_CLAIM.matcher(text.substring(clauseStart, match.start())).find();
    }
}

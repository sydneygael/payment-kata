package org.kata.payment.infrastructure.adapter.out.ai;

import org.kata.payment.domain.usecase.investigation.RunbookPassage;
import org.kata.payment.domain.usecase.investigation.RunbookSearch;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class LexicalRunbookSearch implements RunbookSearch {

    private static final Pattern WORD = Pattern.compile("[a-z]+");
    private static final Set<String> STOP_WORDS = Set.of(
            "and", "are", "been", "but", "can", "for", "from", "has", "have", "how", "its", "not", "payment",
            "payments", "that", "the", "this", "was", "what", "when", "why", "with", "you");
    private static final List<String> SUFFIXES = List.of("ation", "able", "ing", "ed", "es", "s", "e");

    private final RunbookCorpus corpus;
    private final int topK;

    public LexicalRunbookSearch(RunbookCorpus corpus, int topK) {
        this.corpus = corpus;
        this.topK = topK;
    }

    @Override
    public List<RunbookPassage> search(String query) {
        var queryTerms = terms(query);
        return corpus.passages().stream()
                .map(passage -> new Match(passage, score(queryTerms, passage)))
                .filter(match -> match.score() > 0)
                .sorted(Comparator.comparingLong(Match::score).reversed()
                        .thenComparing(match -> match.passage().sourceId()))
                .limit(topK)
                .map(Match::passage)
                .toList();
    }

    private static long score(Set<String> queryTerms, RunbookPassage passage) {
        var passageTerms = terms(passage.title() + " " + passage.section() + " " + passage.content());
        return queryTerms.stream().filter(passageTerms::contains).count();
    }

    private static Set<String> terms(String text) {
        return WORD.matcher(text.toLowerCase(Locale.ROOT)).results()
                .map(result -> result.group())
                .filter(word -> word.length() >= 3 && !STOP_WORDS.contains(word))
                .map(LexicalRunbookSearch::stem)
                .collect(Collectors.toSet());
    }

    private static String stem(String word) {
        return SUFFIXES.stream()
                .filter(suffix -> word.endsWith(suffix) && word.length() - suffix.length() >= 3)
                .findFirst()
                .map(suffix -> word.substring(0, word.length() - suffix.length()))
                .orElse(word);
    }

    private record Match(RunbookPassage passage, long score) {}
}

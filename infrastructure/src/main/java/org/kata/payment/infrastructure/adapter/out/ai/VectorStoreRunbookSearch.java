package org.kata.payment.infrastructure.adapter.out.ai;

import org.kata.payment.domain.usecase.investigation.RunbookPassage;
import org.kata.payment.domain.usecase.investigation.RunbookSearch;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

public class VectorStoreRunbookSearch implements RunbookSearch {

    private final RunbookCorpus corpus;
    private final Map<String, RunbookPassage> passagesById;
    private final VectorStore vectorStore;
    private final int topK;
    private boolean indexed;

    public VectorStoreRunbookSearch(RunbookCorpus corpus, VectorStore vectorStore, int topK) {
        this.corpus = corpus;
        this.passagesById = corpus.passages().stream()
                .collect(Collectors.toMap(RunbookPassage::sourceId, Function.identity()));
        this.vectorStore = vectorStore;
        this.topK = topK;
    }

    public void index() {
        indexOnce();
    }

    @Override
    public List<RunbookPassage> search(String query) {
        if (passagesById.isEmpty()) {
            return List.of();
        }
        indexOnce();
        return vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(topK).build()).stream()
                .map(document -> passagesById.get(document.getId()))
                .filter(Objects::nonNull)
                .toList();
    }

    private synchronized void indexOnce() {
        if (indexed) {
            return;
        }
        vectorStore.add(corpus.passages().stream()
                .map(passage -> new Document(passage.sourceId(),
                        passage.title() + "\n" + passage.section() + "\n" + passage.content(),
                        Map.of("sourceId", passage.sourceId(), "version", passage.version())))
                .toList());
        indexed = true;
    }
}

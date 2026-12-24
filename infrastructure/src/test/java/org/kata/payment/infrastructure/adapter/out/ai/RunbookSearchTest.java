package org.kata.payment.infrastructure.adapter.out.ai;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.usecase.investigation.RunbookPassage;
import org.kata.payment.infrastructure.config.AiInvestigationConfiguration;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class RunbookSearchTest {

    private static final String DOCUMENT = """
            # Sample runbook
            Version: v2

            ## Capture rules
            A payment must be AUTHORIZED before it can be captured.

            ## Escalation
            Escalate to a human reviewer.
            """;

    @Test
    void splitsSectionsWithStableSourceMetadata() {
        var passages = RunbookCorpus.from(List.of(resource("sample.md", DOCUMENT))).passages();

        assertEquals(List.of("runbook:sample:v2:capture-rules", "runbook:sample:v2:escalation"),
                passages.stream().map(RunbookPassage::sourceId).toList());
        assertEquals(new RunbookPassage("runbook:sample:v2:capture-rules", "Sample runbook", "Capture rules", "v2",
                "A payment must be AUTHORIZED before it can be captured."), passages.getFirst());
    }

    @Test
    void ingestsADocumentWithTheSameContentOnlyOnce() {
        var corpus = RunbookCorpus.from(List.of(resource("sample.md", DOCUMENT), resource("copy.md", DOCUMENT)));

        assertEquals(2, corpus.passages().size());
    }

    @Test
    void bundledRunbooksExplainThatANewPaymentMustBeAuthorizedBeforeCapture() {
        var search = new LexicalRunbookSearch(RunbookCorpus.fromClasspath(), 2);

        var passages = search.search("Is this NEW payment immediately capturable?");

        assertEquals(2, passages.size());
        assertTrue(passages.getFirst().content().contains("AUTHORIZED"));
        assertTrue(passages.getFirst().sourceId().startsWith("runbook:payment-state-transitions:v1:"));
    }

    @Test
    void returnsNothingForAnUnrelatedQuestionOrAnEmptyCorpus() {
        assertTrue(new LexicalRunbookSearch(RunbookCorpus.fromClasspath(), 4)
                .search("zebra giraffe xylophone").isEmpty());
        assertTrue(new LexicalRunbookSearch(RunbookCorpus.from(List.of()), 4).search("capture").isEmpty());
    }

    @Test
    void vectorSearchIndexesTheCorpusLazilyAndOnlyOnce() {
        var embeddings = new CountingEmbeddingModel();
        var corpus = RunbookCorpus.from(List.of(resource("sample.md", DOCUMENT)));
        var store = SimpleVectorStore.builder(embeddings).build();
        var search = new VectorStoreRunbookSearch(corpus, store, 5);
        assertEquals(0, embeddings.embeddedDocuments.get());

        var first = search.search("capture");
        var second = search.search("capture");

        assertEquals(2, embeddings.embeddedDocuments.get());
        assertEquals(2, first.size());
        assertEquals(first, second);
        assertEquals("runbook:sample:v2:capture-rules", first.getFirst().sourceId());
    }

    @Test
    void explicitBootstrapIndexesTheCorpusBeforeTheFirstSearch() {
        var embeddings = new CountingEmbeddingModel();
        var corpus = RunbookCorpus.from(List.of(resource("sample.md", DOCUMENT)));
        var search = new VectorStoreRunbookSearch(corpus, SimpleVectorStore.builder(embeddings).build(), 5);

        search.index();

        assertEquals(2, embeddings.embeddedDocuments.get());
        search.search("capture");
        assertEquals(2, embeddings.embeddedDocuments.get());
    }

    @Test
    void failedBootstrapDoesNotStopTheApplication() {
        var store = mock(VectorStore.class);
        doThrow(new IllegalStateException("embedding model unavailable")).when(store).add(anyList());
        var search = new VectorStoreRunbookSearch(
                RunbookCorpus.from(List.of(resource("sample.md", DOCUMENT))), store, 5);
        var bootstrap = new AiInvestigationConfiguration().runbookIndexBootstrap(search);

        assertDoesNotThrow(() -> bootstrap.run(new DefaultApplicationArguments()));
    }

    @Test
    void vectorSearchIgnoresDocumentsOutsideTheAllowedCorpus() {
        var store = SimpleVectorStore.builder(new CountingEmbeddingModel()).build();
        store.add(List.of(new Document("intruder", "capture capture capture", java.util.Map.of())));
        var search = new VectorStoreRunbookSearch(
                RunbookCorpus.from(List.of(resource("sample.md", DOCUMENT))), store, 5);

        assertTrue(search.search("capture").stream()
                .allMatch(passage -> passage.sourceId().startsWith("runbook:sample:v2:")));
    }

    private static Resource resource(String filename, String content) {
        return new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
    }

    private static class CountingEmbeddingModel implements EmbeddingModel {

        private final AtomicInteger embeddedDocuments = new AtomicInteger();

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            var embeddings = new ArrayList<Embedding>();
            for (var text : request.getInstructions()) {
                countCorpusText(text);
                embeddings.add(new Embedding(vector(text), embeddings.size()));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            countCorpusText(document.getText());
            return vector(document.getText());
        }

        private void countCorpusText(String text) {
            if (text.startsWith("Sample runbook")) {
                embeddedDocuments.incrementAndGet();
            }
        }

        private static float[] vector(String text) {
            return new float[]{text.toLowerCase().contains("capture") ? 1 : 0.1f, 1};
        }
    }
}

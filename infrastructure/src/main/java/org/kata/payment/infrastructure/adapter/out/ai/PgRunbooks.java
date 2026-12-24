package org.kata.payment.infrastructure.adapter.out.ai;

import org.kata.payment.domain.usecase.investigation.RunbookPassage;
import org.kata.payment.domain.usecase.investigation.RunbookSearch;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class PgRunbooks implements RunbookSearch {
    private final Map<String, RunbookPassage> passages;
    private final EmbeddingModel embeddings;
    private final DataSource source;
    private final JdbcTemplate jdbc;
    private final String revision;
    private final int topK;
    private final Semaphore permits = new Semaphore(2);
    private static final double MIN_SIMILARITY = 0.65;

    public PgRunbooks(RunbookCorpus corpus, EmbeddingModel embeddings, DataSource source, String model, int topK) {
        this.passages = corpus.passages().stream()
                .collect(Collectors.toMap(RunbookPassage::sourceId, Function.identity()));
        this.embeddings = embeddings;
        this.source = source;
        this.jdbc = new JdbcTemplate(source);
        this.jdbc.setQueryTimeout(5);
        this.revision = RunbookCorpus.sha256(model + "\n" + corpus.passages());
        this.topK = topK;
    }

    public void reindex() {
        new ResourceDatabasePopulator(new ClassPathResource("pgvector/V1__runbooks.sql")).execute(source);
        // Keep the previous index available until every embedding succeeds.
        var vectors = passages.values().stream().collect(Collectors.toMap(RunbookPassage::sourceId,
                p -> vector(p.title() + "\n" + p.section() + "\n" + p.content())));
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(status -> {
            jdbc.execute("lock table ai_runbooks in exclusive mode");
            jdbc.update("delete from ai_runbooks");
            vectors.forEach((id, vector) -> jdbc.update(
                    "insert into ai_runbooks(source_id, revision, embedding) values (?, ?, cast(? as vector))",
                    id, revision, vector));
        });
    }

    @Override
    public List<RunbookPassage> search(String query) {
        if (passages.isEmpty() || !permits.tryAcquire()) {
            return List.of();
        }
        try {
            // Only bundled text can reach the prompt, even if the database is modified.
            return jdbc.queryForList("""
                    select source_id from (
                        select source_id, embedding <=> cast(? as vector) as distance
                        from ai_runbooks where revision = ?
                    ) ranked where distance <= ? order by distance, source_id limit ?
                    """, String.class, vector(query), revision, 1 - MIN_SIMILARITY, topK).stream()
                    .map(passages::get).filter(Objects::nonNull).toList();
        } finally {
            permits.release();
        }
    }

    private String vector(String text) {
        return Arrays.toString(embeddings.embed(text));
    }
}

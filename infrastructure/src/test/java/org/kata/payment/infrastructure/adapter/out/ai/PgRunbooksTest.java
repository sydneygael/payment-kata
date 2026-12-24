package org.kata.payment.infrastructure.adapter.out.ai;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.kata.payment.domain.usecase.investigation.RunbookPassage;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.GenericContainer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@Tag("pgvector")
class PgRunbooksTest {
    @Test
    void persistsAcrossRestartsAndReplacesRemovedDocuments() {
        try (var db = new GenericContainer<>("pgvector/pgvector:pg16")
                .withEnv("POSTGRES_PASSWORD", "test").withExposedPorts(5432)
                .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forLogMessage(
                        ".*database system is ready to accept connections.*\\s", 2))) {
            db.start();
            var source = new DriverManagerDataSource("jdbc:postgresql://" + db.getHost() + ":"
                    + db.getMappedPort(5432) + "/postgres", "postgres", "test");
            var model = mock(EmbeddingModel.class);
            when(model.embed(anyString())).thenReturn(new float[]{1, 0});
            var corpus = new RunbookCorpus(List.of(new RunbookPassage("a", "Title", "Rule", "v1", "Text")));
            var search = new PgRunbooks(corpus, model, source, "model", 1);
            search.reindex();
            search.reindex();
            var restarted = new PgRunbooks(corpus, model, source, "model", 1);
            assertThat(restarted.search("rule")).isEqualTo(corpus.passages());
            assertThat(new PgRunbooks(corpus, model, source, "different-model", 1).search("rule")).isEmpty();
            when(model.embed("unrelated")).thenReturn(new float[]{0, 1});
            assertThat(restarted.search("unrelated")).isEmpty();
            var jdbc = new JdbcTemplate(source);
            assertThat(jdbc.queryForObject("select count(*) from ai_runbooks", Integer.class)).isOne();
            new PgRunbooks(new RunbookCorpus(List.of()), model, source, "model", 1).reindex();
            assertThat(restarted.search("rule")).isEmpty();
        }
    }
}

package org.kata.payment.configuration;

import org.kata.payment.domain.usecase.investigation.Assessment;
import org.kata.payment.domain.usecase.investigation.InvestigationContext;
import org.kata.payment.domain.usecase.investigation.InvestigationModel;
import org.kata.payment.domain.usecase.investigation.ModelAnswer;
import org.kata.payment.domain.usecase.investigation.RunbookPassage;
import org.kata.payment.domain.usecase.investigation.RunbookSearch;
import org.kata.payment.infrastructure.adapter.out.ai.LexicalRunbookSearch;
import org.kata.payment.infrastructure.adapter.out.ai.RunbookCorpus;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

@TestConfiguration(proxyBeanMethods = false)
public class AssistantTestConfiguration {

    @Bean
    public ScriptedModel scriptedModel() {
        return new ScriptedModel();
    }

    @Bean
    @Primary
    public ScriptedRunbookSearch scriptedRunbookSearch() {
        return new ScriptedRunbookSearch();
    }

    public static class ScriptedModel implements InvestigationModel {

        private final List<InvestigationContext> invocations = new CopyOnWriteArrayList<>();
        private volatile Function<InvestigationContext, ModelAnswer> script;

        public ScriptedModel() {
            reset();
        }

        @Override
        public ModelAnswer answer(InvestigationContext context) {
            invocations.add(context);
            return script.apply(context);
        }

        public void script(Function<InvestigationContext, ModelAnswer> script) {
            this.script = script;
        }

        public List<InvestigationContext> invocations() {
            return List.copyOf(invocations);
        }

        public void reset() {
            invocations.clear();
            script = context -> new ModelAnswer(Assessment.INSUFFICIENT_EVIDENCE,
                    "The cause cannot be determined from the available evidence.",
                    List.of(), List.of("Read the current status again."), List.of());
        }
    }

    public static class ScriptedRunbookSearch implements RunbookSearch {

        private final RunbookSearch bundledRunbooks = new LexicalRunbookSearch(RunbookCorpus.fromClasspath(), 4);
        private volatile Function<String, List<RunbookPassage>> script = bundledRunbooks::search;

        @Override
        public List<RunbookPassage> search(String query) {
            return script.apply(query);
        }

        public void script(Function<String, List<RunbookPassage>> script) {
            this.script = script;
        }

        public void reset() {
            script = bundledRunbooks::search;
        }
    }
}

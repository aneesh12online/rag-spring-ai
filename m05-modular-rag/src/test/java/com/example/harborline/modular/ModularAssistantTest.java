package com.example.harborline.modular;

import com.example.harborline.common.ScriptedChatModel;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.expansion.MultiQueryExpander;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.ai.model.chat=none")
@Import(TestInfrastructure.class)
class ModularAssistantTest {

    @Autowired
    ModularAssistant assistant;
    @Autowired
    ScriptedChatModel model;

    @BeforeEach
    void reset() {
        model.reset();
    }

    @Test
    void a_german_question_is_translated_expanded_and_answered_with_sources() {
        String german = "Wie bekomme ich eine gelöschte Datei zurück?";
        model.answer(prompt -> {
            if (prompt.contains("translate")) {
                return "How do I get a deleted file back?";
            }
            if (prompt.contains("other ways to ask")) {
                return "1. How can I restore a file?\n\n2. Where are previous versions of a file?";
            }
            return "Über Browse backups [1].";
        });

        var answer = assistant.ask(german);

        assertThat(answer.text()).isEqualTo("Über Browse backups [1].");
        assertThat(answer.sources().getFirst().getMetadata()).containsEntry("articleId", "restore-files");
        // two helper calls, then the answer; the final prompt has the original question, not the translation
        assertThat(model.prompts()).hasSize(3);
        assertThat(model.lastPrompt()).contains("Question: " + german, "[1] (updated 2026-10-02) Restoring files");
    }

    @Test
    void without_documents_the_model_is_asked_to_decline() {
        model.answer(prompt -> prompt.contains("other ways") ? "" : "How do I bake sourdough bread?");
        var answer = assistant.ask("How do I bake sourdough bread?");
        assertThat(answer.sources()).isEmpty();
        assertThat(model.lastPrompt()).contains("outside your knowledge base").doesNotContain("sourdough");
    }

    /** Models like to put empty lines between the variants. The built-in expander then gives up, with only a warning. */
    @Test
    void the_built_in_expander_is_strict_and_ours_is_not() {
        model.answer("How can I restore a file?\n\nWhere are old versions?");
        Query query = new Query("How do I get a deleted file back?");
        var builtIn = MultiQueryExpander.builder().chatClientBuilder(ChatClient.builder(model)).numberOfQueries(2).build();

        assertThat(builtIn.expand(query)).containsExactly(query);
        assertThat(new ParaphraseExpander(ChatClient.builder(model), 2).expand(query)).hasSize(3);
    }

    @Test
    void the_budget_keeps_the_best_documents_and_at_least_one() {
        var budget = new ContextBudget(10);
        Document small = new Document("one two three four five six");
        Document large = new Document("word ".repeat(100));
        assertThat(budget.process(new Query("x"), List.of(small, large))).containsExactly(small);
        assertThat(budget.process(new Query("x"), List.of(large, small))).containsExactly(large);
    }
}

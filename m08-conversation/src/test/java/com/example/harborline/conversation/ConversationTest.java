package com.example.harborline.conversation;

import com.example.harborline.common.ScriptedChatModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.ai.model.chat=none")
@Import(TestInfrastructure.class)
class ConversationTest {

    @Autowired
    ConversationService service;
    @Autowired
    ScriptedChatModel model;

    @BeforeEach
    void reset() {
        model.reset();
    }

    @Test
    void a_follow_up_is_completed_before_the_search() {
        model.answer("On the Personal plan, versions are kept for 30 days [1].");
        service.ask("c1", "How long are versions kept on the Personal plan?");
        assertThat(model.prompts()).hasSize(1); // no helper call for the first question

        model.answer(prompt -> prompt.contains("Standalone query:")
                ? "How long are versions kept on the Business plan?" : "180 days [1].");
        var reply = service.ask("c1", "And on Business?");

        assertThat(reply.text()).isEqualTo("180 days [1].");
        assertThat(reply.sources()).singleElement()
                .extracting(ConversationService.Source::articleId).isEqualTo("retention");
        // the model sees the history, the new sources and the words of the user
        assertThat(model.lastPrompt()).contains("On the Personal plan, versions", "| Business | 180 days", "Question: And on Business?");
    }

    @Test
    void the_history_keeps_the_questions_and_not_the_sources() {
        service.ask("c2", "How much does a restore drive cost?");
        service.ask("c2", "Thanks. How do I cancel?");
        String prompt = model.lastPrompt();
        assertThat(prompt).contains("How much does a restore drive cost?");
        assertThat(prompt.split("costs 149 euros", -1).length - 1).isLessThanOrEqualTo(1);
    }

    @Test
    void conversations_are_separate() {
        service.ask("c3", "My code word is pelican.");
        service.ask("c4", "What is my code word?");
        assertThat(model.lastPrompt()).doesNotContain("pelican");
    }

    @Test
    void invented_citations_are_dropped() {
        model.answer("It costs 149 euros [1][42].");
        assertThat(service.ask("c5", "How much is a restore drive?").sources())
                .extracting(ConversationService.Source::number).containsExactly(1);
    }

    @Test
    void streaming_sends_text_and_then_the_sources() {
        model.answer("It costs 149 euros [1].");
        var events = service.stream("c6", "How much is a restore drive?").collectList().block();
        assertThat(events).extracting(e -> e.event()).startsWith("text").endsWith("text", "sources");
        assertThat(events.getLast().data().toString()).contains("restore-drive");
        // the streamed answer is part of the history as well
        service.ask("c6", "And how long does it take?");
        assertThat(model.lastPrompt()).contains("It costs 149 euros [1].");
    }
}

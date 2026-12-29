package com.example.harborline.firstrag;

import com.example.harborline.common.ScriptedChatModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.ai.model.chat=none")
@AutoConfigureMockMvc
@Import(TestInfrastructure.class)
class HelpAssistantTest {

    @Autowired
    HelpAssistant assistant;
    @Autowired
    ScriptedChatModel model;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    HelpCenterLoader loader;
    @Autowired
    MockMvcTester mvc;

    @BeforeEach
    void reset() {
        model.reset();
    }

    @Test
    void the_answer_comes_with_its_sources() {
        model.answer("Up to 20 GB.");

        var answer = assistant.ask("How large may a ZIP download be?");

        assertThat(answer.text()).isEqualTo("Up to 20 GB.");
        assertThat(answer.sources()).first().extracting(HelpAssistant.Source::articleId).isEqualTo("restore-files");
        assertThat(model.lastPrompt()).contains("A ZIP download is limited to 20 GB");
    }

    @Test
    void internal_articles_never_reach_the_prompt() {
        var answer = assistant.ask("How do I force the release of a vault lock?");

        assertThat(model.lastPrompt()).doesNotContain("vaultctl");
        assertThat(answer.sources()).noneMatch(source -> source.articleId().startsWith("internal"));
    }

    @Test
    void an_unrelated_question_finds_nothing() {
        assertThat(assistant.ask("How do I bake sourdough bread?").sources()).isEmpty();
    }

    @Test
    void loading_twice_does_not_create_duplicates() {
        int before = jdbc.sql("select count(*) from vector_store").query(Integer.class).single();
        loader.run(null);
        assertThat(jdbc.sql("select count(*) from vector_store").query(Integer.class).single()).isEqualTo(before);
    }

    @Test
    void an_empty_question_is_rejected() {
        assertThat(mvc.post().uri("/ask").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\" \"}"))
                .hasStatus(400);
    }
}

package com.example.harborline.foundations;

import com.example.harborline.common.ScriptedChatModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.ai.model.chat=none")
@AutoConfigureMockMvc
class FoundationsTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class TestModel {
        @Bean
        @Primary
        ScriptedChatModel scriptedChatModel() {
            return new ScriptedChatModel();
        }
    }

    @Autowired
    ScriptedChatModel model;
    @Autowired
    MockMvcTester mvc;

    @BeforeEach
    void reset() {
        model.reset();
    }

    @Test
    void the_plain_assistant_sends_only_the_question() {
        assertThat(mvc.get().uri("/plain").param("question", "How large may a ZIP download be?")).hasStatusOk();
        assertThat(model.lastPrompt()).contains("How large may a ZIP download be?").doesNotContain("20 GB");
    }

    @Test
    void the_advisor_adds_the_matching_text() {
        model.answer("20 GB");
        assertThat(mvc.get().uri("/rag").param("question", "How large may a ZIP download be?"))
                .bodyText().isEqualTo("20 GB");
        assertThat(model.lastPrompt()).contains("A ZIP download is limited to 20 GB");
    }

    @Test
    void similarity_endpoint() {
        assertThat(mvc.get().uri("/similarity").param("a", "restore a file").param("b", "bring back a document"))
                .bodyText().satisfies(value -> assertThat(Double.parseDouble(value)).isGreaterThan(0.3));
    }
}

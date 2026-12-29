package com.example.harborline.capstone;

import com.example.harborline.common.Article;
import com.example.harborline.common.GoldenSet;
import com.example.harborline.common.HelpCenter;
import com.example.harborline.common.RetrievalMetrics;
import com.example.harborline.common.ScriptedChatModel;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.rag.Query;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

/** No reranker runs in the tests, so this also shows that the assistant works without it. */
@SpringBootTest(properties = {"spring.ai.model.chat=none", "rerank.url=http://localhost:1"})
@AutoConfigureMockMvc
@Import(TestInfrastructure.class)
class CapstoneTest {

    @Autowired
    MockMvcTester mvc;
    @Autowired
    ScriptedChatModel model;
    @Autowired
    KnowledgeRetriever retriever;
    @Autowired
    KnowledgeSync sync;

    @BeforeEach
    void reset() {
        model.reset();
    }

    @Test
    void a_conversation_with_sources() {
        model.answer("Versions are kept for 30 days on the Personal plan [1].");
        assertThat(ask("anna", "c1", "How long are versions kept on the Personal plan?")).bodyJson()
                .extractingPath("$.sources[0].articleId").isEqualTo("retention");
        model.answer(p -> p.contains("Standalone query:") ? "How long are versions kept on the Business plan?" : "180 days [1].");
        assertThat(ask("anna", "c1", "And on Business?")).bodyText().contains("180 days");
    }

    @Test
    void users_cannot_share_a_conversation_id() {
        ask("sam", "same", "My code word is pelican.");
        ask("anna", "same", "What is my code word?");
        assertThat(model.lastPrompt()).doesNotContain("pelican");
    }

    @Test
    void internal_knowledge_is_for_staff() {
        ask("anna", "c2", "How do I force the release of a vault lock?");
        assertThat(model.lastPrompt()).doesNotContain("vaultctl");
        ask("sam", "c3", "How do I force the release of a vault lock?");
        assertThat(model.lastPrompt()).contains("vaultctl unlock --force");
    }

    @Test
    void an_answer_without_words_is_no_answer() {
        model.answer("[1]");
        assertThat(ask("anna", "c5", "How do I release a vault lock?")).bodyJson()
                .extractingPath("$.answered").isEqualTo(false);
    }

    @Test
    void a_search_without_access_rules_is_an_error() {
        assertThatThrownBy(() -> retriever.retrieve(new Query("prices"))).hasMessage("No access rules in the query");
    }

    @Test
    void only_changed_articles_are_embedded_again() {
        assertThat(sync.sync(HelpCenter.articles())).isZero();
        List<Article> changed = new ArrayList<>(HelpCenter.articles());
        Article first = changed.removeFirst();
        changed.removeLast();
        changed.add(new Article(first.id(), first.title(), first.product(), first.version(), first.audience(),
                first.updated(), first.markdown() + "\n\n## New\nText."));
        assertThat(sync.sync(changed)).isEqualTo(2); // one changed, one removed
        assertThat(sync.sync(HelpCenter.articles())).isEqualTo(2);
    }

    @Test
    void retrieval_quality_without_the_reranker() {
        var metrics = RetrievalMetrics.of(GoldenSet.answerable(), question -> retriever.retrieve(
                        new Query(question, List.of(), Map.of(KnowledgeRetriever.AUDIENCES, List.of("public")))).stream()
                .map(d -> (String) d.getMetadata().get("articleId")).toList());
        System.out.println("CAPSTONE " + metrics);
        assertThat(metrics.recallAt5()).isGreaterThan(0.9);
    }

    @Test
    void feedback_and_open_questions() throws Exception {
        model.answer("Restart it [1].");
        String url = "/answers/" + JsonPath.read(ask("anna", "c4", "Why is the light on my router red?").getResponse()
                .getContentAsString(), "$.id") + "/feedback";
        assertThat(rate("sam", url)).hasStatus(404); // sam did not ask this question
        assertThat(rate("anna", url)).hasStatus(204);
        assertThat(mvc.get().uri("/open-questions").with(httpBasic("anna", "demo"))).hasStatus(403);
        assertThat(mvc.get().uri("/open-questions").with(httpBasic("sam", "demo"))).bodyText().contains("router");
    }

    private MvcTestResult rate(String user, String url) {
        return mvc.put().uri(url).with(httpBasic(user, "demo"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"helpful\":false}").exchange();
    }

    private MvcTestResult ask(String user, String conversation, String question) {
        return mvc.post().uri("/conversations/" + conversation + "/messages").with(httpBasic(user, "demo"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"" + question + "\"}").exchange();
    }
}

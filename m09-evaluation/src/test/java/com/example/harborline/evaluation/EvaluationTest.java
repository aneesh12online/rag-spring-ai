package com.example.harborline.evaluation;

import com.example.harborline.common.GoldenSet;
import com.example.harborline.common.RetrievalMetrics;
import com.example.harborline.common.ScriptedChatModel;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.evaluation.FactCheckingEvaluator;
import org.springframework.ai.chat.evaluation.RelevancyEvaluator;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.ai.model.chat=none")
@Import(TestInfrastructure.class)
class EvaluationTest {

    static final EvaluationRequest REQUEST = new EvaluationRequest("How large may a ZIP download be?",
            List.of(new Document("A ZIP download is limited to 20 GB.")), "Up to 20 GB.");

    @Autowired
    AssistantUnderTest assistant;
    @Autowired
    ScriptedChatModel model;

    @BeforeEach
    void reset() {
        model.reset();
    }

    /** The gate for every build: no language model, a few seconds. */
    @Test
    void retrieval_does_not_get_worse() {
        var metrics = RetrievalMetrics.of(GoldenSet.answerable(), assistant::retrieve);
        System.out.println("GATE " + metrics);
        // the values of the last release, minus one question
        assertThat(metrics.recallAt5()).isGreaterThanOrEqualTo(0.81);
        assertThat(metrics.mrr()).isGreaterThanOrEqualTo(0.79);
    }

    @Test
    void the_built_in_evaluators_want_one_word() {
        var facts = FactCheckingEvaluator.builder(ChatClient.builder(model)).build();
        var relevancy = RelevancyEvaluator.builder().chatClientBuilder(ChatClient.builder(model)).build();
        model.answer("Yes");
        assertThat(facts.evaluate(REQUEST).isPass()).isTrue();
        assertThat(relevancy.evaluate(REQUEST).isPass()).isTrue();
        model.answer("Yes, the document supports the claim.");
        assertThat(facts.evaluate(REQUEST).isPass()).isFalse(); // a correct answer that counts as a failure
        assertThat(relevancy.evaluate(REQUEST).isPass()).isFalse();
    }

    @Test
    void our_evaluator_reads_a_structured_judgement() {
        model.answer("{\"reason\":\"The source says 20 GB.\",\"supported\":true}");
        var response = new FaithfulnessEvaluator(ChatClient.builder(model)).evaluate(REQUEST);
        assertThat(response.isPass()).isTrue();
        assertThat(response.getFeedback()).isEqualTo("The source says 20 GB.");
        assertThat(model.lastPrompt()).contains("A ZIP download is limited to 20 GB.", "Up to 20 GB.");
    }
}

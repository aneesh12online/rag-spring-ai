package com.example.harborline.advanced;

import com.example.harborline.common.HelpCenter;
import com.example.harborline.common.ScriptedChatModel;
import com.example.harborline.common.SectionSplitter;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.ai.model.chat=none")
@Import(TestInfrastructure.class)
class AdvancedTest {

    @Autowired
    ScriptedChatModel model;
    @Autowired
    VectorStore vectorStore;
    @Autowired
    QuestionRouter router;
    @Autowired
    CorrectiveRag corrective;
    @Autowired
    HelpCenterTools tools;
    @Autowired
    ConceptGraph graph;
    @Autowired
    ConceptExtractor extractor;

    @BeforeEach
    void reset() {
        model.reset();
    }

    @Test
    void hyde_adds_an_invented_answer_and_keeps_the_question() {
        model.answer("Send the drive back within 30 days and we refund the deposit.");
        Query query = new HypotheticalAnswerTransformer(ChatClient.builder(model)).transform(new Query("Do I get money back?"));
        assertThat(query.text()).startsWith("Do I get money back?\n").contains("refund the deposit");
    }

    @Test
    void step_back_asks_two_questions() {
        model.answer("How long are backups kept?");
        assertThat(new StepBackExpander(ChatClient.builder(model)).expand(new Query("Can I restore a file from 4 March?")))
                .extracting(Query::text).containsExactly("Can I restore a file from 4 March?", "How long are backups kept?");
    }

    @Test
    void the_router_understands_the_model_and_survives_nonsense() {
        model.answer("{\"route\":\"ACCOUNT\"}");
        assertThat(router.route("Did my laptop finish its backup?")).isEqualTo(QuestionRouter.Route.ACCOUNT);
        model.answer("I think this is about backups");
        assertThat(router.route("Did my laptop finish its backup?")).isEqualTo(QuestionRouter.Route.HELP_CENTER);
    }

    @Test
    void small_chunks_are_replaced_by_their_articles() {
        List<Document> chunks = new SectionSplitter().split(HelpCenter.articles().stream()
                .filter(a -> a.id().equals("cancel")).findFirst().orElseThrow());
        List<Document> parents = new ParentDocuments(3).process(new Query("x"), chunks);
        assertThat(parents).singleElement().extracting(Document::getText).asString()
                .contains("## When it ends", "## Coming back");
    }

    @Test
    void contextual_chunks_start_with_the_sentence_of_the_model() {
        model.answer("This part of the retention article lists the default periods per plan.");
        var enriched = new ContextualEnricher(ChatClient.builder(model)).enrich("whole text", List.of(new Document("| Personal | 30 days |")));
        assertThat(enriched.getFirst().getText()).startsWith("This part of the retention article").endsWith("| 30 days |");
    }

    @Test
    void corrective_rag_searches_again_with_better_words() {
        var judged = new AtomicInteger();
        model.answer(prompt -> {
            if (prompt.contains("Do these texts contain")) {
                return judged.incrementAndGet() == 1 ? "{\"sufficient\":false,\"betterQuery\":\"cost of a restore drive\"}"
                        : "{\"sufficient\":true,\"betterQuery\":\"\"}";
            }
            return "149 euros.";
        });
        var answer = corrective.ask("What is the price of the emergency disk thing?");
        assertThat(answer).isEqualTo(new CorrectiveRag.Answer("149 euros.", 2));
        assertThat(model.lastPrompt()).contains("costs 149 euros");
    }

    @Test
    void corrective_rag_gives_up_instead_of_inventing() {
        model.answer("{\"sufficient\":false,\"betterQuery\":\"bread\"}");
        assertThat(corrective.ask("How do I bake bread?").text()).startsWith("I could not find this");
        assertThat(model.prompts()).hasSize(2);
    }

    @Test
    void the_search_tool_returns_public_sections_only() {
        assertThat(tools.searchHelpCenter("forced release of a vault lock")).hasSize(3)
                .noneMatch(hit -> hit.text().contains("vaultctl"));
    }

    @Test
    void the_graph_finds_an_article_that_the_words_do_not() {
        graph.addMention("gdpr", "Data protection and GDPR", "Legal hold");
        graph.addMention("retention", "How long backups are kept", "legal hold");
        graph.addMention("retention", "How long backups are kept", "nightly clean-up");
        graph.addMention("error-hl-4012", "Error HL-4012", "nightly clean-up");

        assertThat(graph.neighbours(List.of("gdpr"), 5)).containsExactly(new ConceptGraph.Neighbour("retention", "legal hold"));

        var start = VectorStoreDocumentRetriever.builder().vectorStore(vectorStore).topK(1).build();
        var found = new GraphRetriever(start, graph).retrieve(new Query("What does error HL-4012 mean?"));
        assertThat(found).extracting(d -> d.getMetadata().get("articleId")).contains("error-hl-4012", "retention");
        assertThat(found.getLast().getMetadata()).containsEntry("via", "nightly clean-up");
    }

    @Test
    void concepts_from_the_model() {
        model.answer("{\"names\":[\"legal hold\",\"nightly clean-up\"]}");
        assertThat(extractor.extract(HelpCenter.articles().getFirst())).containsExactly("legal hold", "nightly clean-up");
    }

    /** A model that asks for a search first and then answers with what it got. */
    @Test
    void the_agent_runs_the_tool_that_the_model_asks_for() {
        ChatModel toolUser = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                var last = prompt.getInstructions().getLast();
                AssistantMessage message = last instanceof ToolResponseMessage result
                        ? new AssistantMessage("Found: " + result.getResponses().getFirst().responseData())
                        : AssistantMessage.builder().content("").toolCalls(List.of(new AssistantMessage.ToolCall(
                                "1", "function", "searchHelpCenter", "{\"query\":\"price of a restore drive\"}"))).build();
                return new ChatResponse(List.of(new Generation(message)));
            }

            /** With plain ChatOptions the client would leave out all tools, without a word. */
            @Override
            public ChatOptions getOptions() {
                return ToolCallingChatOptions.builder().build();
            }
        };
        assertThat(new AgenticAssistant(ChatClient.builder(toolUser), tools).ask("What does the drive cost?"))
                .contains("149 euros");
    }
}

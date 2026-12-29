package com.example.harborline.evaluation;

import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;

/** The pipeline that we measure. Retrieval and answer can be called separately. */
@Component
class AssistantUnderTest {

    static final String NO_ANSWER = "I could not find this in our help center.";

    private static final PromptTemplate PROMPT = new PromptTemplate("""
            Answer the question of a customer with the articles below and nothing else.
            If the articles do not contain the answer, reply exactly: %s
            Answer in at most two sentences. Keep numbers and names exactly as they are written.

            Articles:
            {context}

            Question: {query}
            """.formatted(NO_ANSWER));

    private final DocumentRetriever retriever;
    private final ChatClient chatClient;

    AssistantUnderTest(ChatClient.Builder builder, VectorStore vectorStore) {
        this.retriever = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore).topK(5)
                .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build())
                .build();
        this.chatClient = builder.clone().defaultAdvisors(RetrievalAugmentationAdvisor.builder()
                .documentRetriever(retriever)
                .queryAugmenter(ContextualQueryAugmenter.builder().promptTemplate(PROMPT).build())
                .build()).build();
    }

    record Answer(String text, List<Document> documents) {
    }

    List<String> retrieve(String question) {
        return retriever.retrieve(new Query(question)).stream()
                .map(d -> (String) d.getMetadata().get("articleId")).toList();
    }

    Answer answer(String question) {
        var response = chatClient.prompt().user(question).call().chatResponse();
        return new Answer(response.getResult().getOutput().getText(),
                response.getMetadata().get(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT));
    }
}

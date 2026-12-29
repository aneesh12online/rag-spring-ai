package com.example.harborline.conversation;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ConversationConfig {

    private static final PromptTemplate PROMPT = new PromptTemplate("""
            Answer the question with the numbered sources. Use only the sources and cite them like [1].
            If they do not contain the answer, say that the help center does not cover this.

            Sources:
            {context}

            Question: {query}
            """);

    /** In memory, for one instance. The starter spring-ai-starter-model-session-jdbc keeps sessions in a database. */
    @Bean
    SessionService sessionService() {
        return DefaultSessionService.builder()
                .sessionRepository(InMemorySessionRepository.builder().build())
                .build();
    }

    @Bean
    ChatClient conversationClient(ChatClient.Builder builder, VectorStore vectorStore, SessionService sessions) {
        ChatClient.Builder helper = builder.clone();
        var rag = RetrievalAugmentationAdvisor.builder()
                .queryTransformers(new FollowUpTransformer(helper))
                .documentRetriever(VectorStoreDocumentRetriever.builder()
                        .vectorStore(vectorStore)
                        .topK(5)
                        .similarityThreshold(0.25)
                        .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build())
                        .build())
                .queryAugmenter(ContextualQueryAugmenter.builder()
                        .promptTemplate(PROMPT)
                        .documentFormatter(ConversationConfig::numbered)
                        .build())
                .build();
        return builder
                .defaultAdvisors(SessionAdvisors.builder(sessions).build()) // loads and saves the messages
                .defaultAdvisors(rag)                                      // runs later, so it sees the history
                .build();
    }

    static String numbered(List<Document> documents) {
        return IntStream.range(0, documents.size())
                .mapToObj(i -> "[" + (i + 1) + "] " + documents.get(i).getText())
                .collect(Collectors.joining("\n\n"));
    }
}

package com.example.harborline.modular;

import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.preretrieval.query.transformation.TranslationQueryTransformer;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

@Service
class ModularAssistant {

    private static final PromptTemplate PROMPT = new PromptTemplate("""
            Answer the question of a customer with the numbered sources below.

            Rules:
            - Use only the sources, and put the number of the source behind every statement, like [2].
            - If the sources disagree, trust the one with the latest date and say so.
            - If they do not contain the answer, say that the help center does not cover this.
            - Answer in the language of the question.

            Sources:
            {context}

            Question: {query}
            """);

    private final ChatClient chatClient;

    ModularAssistant(ChatClient.Builder builder, VectorStore vectorStore) {
        // the helper calls get a client of their own, without the advisor
        ChatClient helper = builder.clone().build();
        var rag = RetrievalAugmentationAdvisor.builder()
                // before the search
                .queryTransformers(TranslationQueryTransformer.builder()
                        .chatClientBuilder(helper.mutate())
                        .targetLanguage("English")
                        .build())
                .queryExpander(new ParaphraseExpander(helper.mutate(), 2))
                // the search, once per query and in parallel
                .documentRetriever(VectorStoreDocumentRetriever.builder()
                        .vectorStore(vectorStore)
                        .topK(8)
                        .similarityThreshold(0.25)
                        .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build())
                        .build())
                // after the search
                .documentJoiner(new FusionJoiner(8))
                .documentPostProcessors(new ContextBudget(600))
                // the prompt
                .queryAugmenter(ContextualQueryAugmenter.builder()
                        .promptTemplate(PROMPT)
                        .documentFormatter(new NumberedSources())
                        .build())
                .build();
        this.chatClient = builder.clone().defaultAdvisors(rag).build();
    }

    record Answer(String text, List<Document> sources) {
    }

    Answer ask(String question) {
        ChatResponse response = chatClient.prompt().user(question).call().chatResponse();
        List<Document> sources = response.getMetadata().get(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT);
        return new Answer(response.getResult().getOutput().getText(), sources);
    }
}

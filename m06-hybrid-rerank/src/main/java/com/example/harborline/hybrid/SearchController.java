package com.example.harborline.hybrid;

import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SearchController {

    private final HybridRetriever retriever;
    private final CrossEncoderReranker reranker;
    private final ChatClient chatClient;

    SearchController(HybridRetriever retriever, CrossEncoderReranker reranker, ChatClient.Builder builder) {
        this.retriever = retriever;
        this.reranker = reranker;
        this.chatClient = builder.defaultAdvisors(RetrievalAugmentationAdvisor.builder()
                .documentRetriever(retriever)
                .documentPostProcessors(reranker)
                .build()).build();
    }

    record Hit(String article, String section, double score) {
    }

    /** Shows what the model would get. Worth having in every RAG application. */
    @GetMapping("/search")
    List<Hit> search(@RequestParam String question, @RequestParam(defaultValue = "true") boolean rerank) {
        Query query = new Query(question);
        List<Document> documents = retriever.retrieve(query);
        return (rerank ? reranker.process(query, documents) : documents).stream()
                .map(d -> new Hit((String) d.getMetadata().get("articleId"), (String) d.getMetadata().get("section"), d.getScore()))
                .toList();
    }

    @GetMapping("/ask")
    String ask(@RequestParam String question) {
        return chatClient.prompt().user(question).call().content();
    }
}

package com.example.harborline.foundations;

import com.example.harborline.common.SectionSplitter;
import com.example.harborline.common.Vectors;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

/** RAG without a framework class: the four steps of the query pipeline in one method. */
@Component
class HandmadeRagAdvisor implements BaseAdvisor {

    private final EmbeddingModel embeddingModel;
    private final List<Document> chunks = SectionSplitter.helpCenter();
    private final List<float[]> vectors;

    HandmadeRagAdvisor(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
        this.vectors = embeddingModel.embed(chunks.stream().map(Document::getText).toList());
    }

    @Override
    public ChatClientRequest before(ChatClientRequest request, AdvisorChain chain) {
        String question = request.prompt().getUserMessage().getText();
        // 1. turn the question into a vector
        float[] vector = embeddingModel.embed(question);
        // 2. find the closest chunks
        String context = IntStream.range(0, chunks.size()).boxed()
                .sorted(Comparator.comparingDouble(i -> -Vectors.cosine(vector, vectors.get(i))))
                .limit(3)
                .map(i -> chunks.get(i).getText())
                .collect(Collectors.joining("\n\n"));
        // 3. put them into the prompt
        String augmented = """
                Answer the question from the context. If the context does not contain the answer, say so.

                Context:
                %s

                Question: %s
                """.formatted(context, question);
        // 4. let the model answer
        return request.mutate().prompt(request.prompt().augmentUserMessage(augmented)).build();
    }

    @Override
    public ChatClientResponse after(ChatClientResponse response, AdvisorChain chain) {
        return response;
    }

    @Override
    public int getOrder() {
        return 0;
    }
}

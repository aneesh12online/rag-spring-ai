package com.example.harborline.foundations;

import com.example.harborline.common.Vectors;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AskController {

    private final PlainAssistant plain;
    private final ChatClient withKnowledge;
    private final EmbeddingModel embeddingModel;

    AskController(PlainAssistant plain, ChatClient.Builder builder, HandmadeRagAdvisor rag, EmbeddingModel embeddingModel) {
        this.plain = plain;
        this.withKnowledge = builder.defaultAdvisors(rag).build();
        this.embeddingModel = embeddingModel;
    }

    @GetMapping("/plain")
    String plain(@RequestParam String question) {
        return plain.ask(question);
    }

    @GetMapping("/rag")
    String rag(@RequestParam String question) {
        return withKnowledge.prompt().user(question).call().content();
    }

    @GetMapping("/similarity")
    double similarity(@RequestParam String a, @RequestParam String b) {
        return Vectors.cosine(embeddingModel.embed(a), embeddingModel.embed(b));
    }
}

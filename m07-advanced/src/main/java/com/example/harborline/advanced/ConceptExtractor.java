package com.example.harborline.advanced;

import com.example.harborline.common.Article;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/** Lets a model read an article and name the concepts in it. This is the expensive part of every GraphRAG. */
@Component
class ConceptExtractor {

    record Concepts(List<String> names) {
    }

    private final ChatClient chatClient;

    ConceptExtractor(ChatClient.Builder builder) {
        this.chatClient = builder.clone().build();
    }

    List<String> extract(Article article) {
        Concepts concepts = chatClient.prompt()
                .user(user -> user.text("""
                        List at most six concepts of this help article: features, plans, error codes, tools.
                        Use the singular and lower case, for example "nightly clean-up" or "legal hold".

                        {text}
                        """).param("text", article.markdown()))
                .call().entity(Concepts.class);
        return concepts == null || concepts.names() == null ? List.of() : concepts.names();
    }
}

package com.example.harborline.advanced;

import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.expansion.QueryExpander;

/** Step-back: searches for the general rule behind a very specific question as well. */
class StepBackExpander implements QueryExpander {

    private final ChatClient chatClient;

    StepBackExpander(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @Override
    public List<Query> expand(Query query) {
        String general = chatClient.prompt()
                .user(user -> user.text("""
                        Rewrite the question as a more general one about the rule or feature behind it.
                        Example: "Can I restore a file from 4 March?" becomes "How long are backups kept?"
                        Write only the general question.
                        Question: {question}
                        """).param("question", query.text()))
                .call().content();
        return general == null || general.isBlank() ? List.of(query)
                : List.of(query, query.mutate().text(general.strip()).build());
    }
}

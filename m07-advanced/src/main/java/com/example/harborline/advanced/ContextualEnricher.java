package com.example.harborline.advanced;

import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;

/** Contextual retrieval: a model writes one sentence that says where a chunk belongs. Runs once, at ingestion. */
class ContextualEnricher {

    private final ChatClient chatClient;

    ContextualEnricher(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    List<Document> enrich(String wholeDocument, List<Document> chunks) {
        return chunks.stream().map(chunk -> {
            String context = chatClient.prompt()
                    .user(user -> user.text("""
                            <document>
                            {document}
                            </document>
                            Here is a part of this document:
                            <part>
                            {part}
                            </part>
                            Write one short sentence that says what this part is about and which product, plan or
                            error it belongs to, so that it can be found alone. Write only the sentence.
                            """)
                            .param("document", wholeDocument).param("part", chunk.getText()))
                    .call().content();
            return chunk.mutate().text(context.strip() + "\n" + chunk.getText()).build();
        }).toList();
    }
}

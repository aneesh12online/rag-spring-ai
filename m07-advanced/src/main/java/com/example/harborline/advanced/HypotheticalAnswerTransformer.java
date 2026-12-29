package com.example.harborline.advanced;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;

/** HyDE: searches with an invented answer, because an answer looks more like the articles than a question does. */
class HypotheticalAnswerTransformer implements QueryTransformer {

    private final ChatClient chatClient;

    HypotheticalAnswerTransformer(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @Override
    public Query transform(Query query) {
        String invented = chatClient.prompt()
                .user(user -> user.text("""
                        Write two sentences from the help center of a backup service that answer this question.
                        Invent details if you do not know them. Write only the two sentences.
                        Question: {question}
                        """).param("question", query.text()))
                .call().content();
        // the question stays in the query, so a wrong invention cannot lead the search completely astray
        return invented == null || invented.isBlank() ? query
                : query.mutate().text(query.text() + "\n" + invented.strip()).build();
    }
}

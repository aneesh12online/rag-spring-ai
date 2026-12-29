package com.example.harborline.conversation;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.transformation.CompressionQueryTransformer;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;

/** Turns "and for the Business plan?" into a complete question. The first question of a conversation stays as it is. */
class FollowUpTransformer implements QueryTransformer {

    private final QueryTransformer compression;

    FollowUpTransformer(ChatClient.Builder builder) {
        this.compression = CompressionQueryTransformer.builder().chatClientBuilder(builder).build();
    }

    @Override
    public Query transform(Query query) {
        boolean firstQuestion = query.history().stream()
                .noneMatch(message -> message.getMessageType() == MessageType.ASSISTANT);
        return firstQuestion ? query : compression.transform(query);
    }
}

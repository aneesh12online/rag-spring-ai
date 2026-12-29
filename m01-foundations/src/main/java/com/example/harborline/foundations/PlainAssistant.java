package com.example.harborline.foundations;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/** A model without any knowledge about Harborline. */
@Service
class PlainAssistant {

    private final ChatClient chatClient;

    PlainAssistant(ChatClient.Builder builder) {
        this.chatClient = builder
                .defaultSystem("You answer questions of customers of Harborline, a backup service. Be brief.")
                .build();
    }

    String ask(String question) {
        return chatClient.prompt()
                .user(question)
                .call()
                .content();
    }
}

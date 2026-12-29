package com.example.harborline.advanced;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
class AgenticAssistant {

    private final ChatClient chatClient;

    AgenticAssistant(ChatClient.Builder builder, HelpCenterTools tools) {
        this.chatClient = builder.clone()
                .defaultSystem("""
                        You help customers of Harborline, a backup service.
                        Look facts up with the tools before you answer. Never answer from memory.
                        If two searches do not find the answer, say that you do not know.
                        """)
                .defaultTools(tools)
                .build();
    }

    String ask(String question) {
        return chatClient.prompt().user(question).call().content();
    }
}

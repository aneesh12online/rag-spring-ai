package com.example.harborline.conversation;

import com.example.harborline.common.SectionSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
record HelpCenterLoader(VectorStore vectorStore) implements ApplicationRunner {

    @Override
    public void run(ApplicationArguments args) {
        vectorStore.add(SectionSplitter.helpCenter());
    }
}

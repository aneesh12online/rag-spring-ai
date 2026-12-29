package com.example.harborline.evaluation;

import com.example.harborline.common.SectionSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
record HelpCenterLoader(VectorStore vectorStore) implements ApplicationRunner {

    @Override
    public void run(ApplicationArguments args) {
        vectorStore.add(SectionSplitter.helpCenter());
    }
}

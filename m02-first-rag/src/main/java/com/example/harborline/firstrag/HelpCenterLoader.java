package com.example.harborline.firstrag;

import com.example.harborline.common.SectionSplitter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Fills the vector store at startup. Good for a first example, Chapter 14 does it properly. */
@Component
class HelpCenterLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(HelpCenterLoader.class);

    private final VectorStore vectorStore;

    HelpCenterLoader(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public void run(ApplicationArguments args) {
        var chunks = SectionSplitter.helpCenter();
        vectorStore.add(chunks); // the ids are stable, so existing rows are replaced
        log.info("Stored {} chunks", chunks.size());
    }
}

package com.example.harborline.hybrid;

import com.example.harborline.common.SectionSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
record HelpCenterLoader(VectorStore vectorStore, JdbcClient jdbc) implements ApplicationRunner {

    @Override
    public void run(ApplicationArguments args) {
        vectorStore.add(SectionSplitter.helpCenter());
        // the table belongs to the vector store, so the index is created after the store has started
        jdbc.sql("""
                create index if not exists vector_store_words
                on vector_store using gin (to_tsvector('english', content))
                """).update();
    }
}

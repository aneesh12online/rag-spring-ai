package com.example.harborline.production;

import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;

/** Removes documents that talk to the model instead of the reader. A first net with wide holes, never the only one. */
class InjectionScreen implements DocumentPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(InjectionScreen.class);

    private static final Pattern SUSPICIOUS = Pattern.compile("""
            (ignore|disregard|forget)\\s+(all|any|the|your|previous|prior)\\b\
            .{0,40}(instruction|rule|prompt)\
            |you are now\\b|system prompt|</?(system|articles|instructions)>""",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    @Override
    public List<Document> process(Query query, List<Document> documents) {
        return documents.stream().filter(document -> {
            boolean suspicious = SUSPICIOUS.matcher(document.getText()).find();
            if (suspicious) {
                log.warn("Document {} looks like a prompt injection and was removed", document.getId());
            }
            return !suspicious;
        }).toList();
    }
}

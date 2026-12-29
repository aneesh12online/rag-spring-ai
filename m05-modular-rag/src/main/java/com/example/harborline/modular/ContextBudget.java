package com.example.harborline.modular;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;
import org.springframework.ai.tokenizer.TokenCountEstimator;

/** Keeps the best documents until the token budget is used up. */
class ContextBudget implements DocumentPostProcessor {

    private final TokenCountEstimator tokens = new JTokkitTokenCountEstimator();
    private final int maxTokens;

    ContextBudget(int maxTokens) {
        this.maxTokens = maxTokens;
    }

    @Override
    public List<Document> process(Query query, List<Document> documents) {
        List<Document> kept = new ArrayList<>();
        int used = 0;
        for (Document document : documents) {
            used += tokens.estimate(document.getText());
            if (used > maxTokens && !kept.isEmpty()) {
                break;
            }
            kept.add(document);
        }
        return kept;
    }
}

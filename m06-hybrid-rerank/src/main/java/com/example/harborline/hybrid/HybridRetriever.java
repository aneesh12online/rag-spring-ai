package com.example.harborline.hybrid;

import com.example.harborline.common.RankFusion;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Component;

/** Asks both searches at the same time and joins the two rankings. */
@Component
class HybridRetriever implements DocumentRetriever {

    private final DocumentRetriever vector;
    private final KeywordRetriever keyword;
    private final AsyncTaskExecutor executor;

    HybridRetriever(VectorStore vectorStore, KeywordRetriever keyword, AsyncTaskExecutor applicationTaskExecutor) {
        this.vector = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .topK(20)
                .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build())
                .build();
        this.keyword = keyword;
        this.executor = applicationTaskExecutor;
    }

    @Override
    public List<Document> retrieve(Query query) {
        CompletableFuture<List<Document>> words = executor.submitCompletable(() -> keyword.retrieve(query));
        List<Document> meaning = vector.retrieve(query);
        return RankFusion.fuse(List.of(meaning, words.join()), 20);
    }
}

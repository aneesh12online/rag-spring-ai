package com.example.harborline.modular;

import com.example.harborline.common.RankFusion;
import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.join.DocumentJoiner;

/** Joins the results of several queries by their places, not by their scores. */
class FusionJoiner implements DocumentJoiner {

    private final int topK;

    FusionJoiner(int topK) {
        this.topK = topK;
    }

    @Override
    public List<Document> join(Map<Query, List<List<Document>>> documentsForQuery) {
        return RankFusion.fuse(documentsForQuery.values().stream().flatMap(List::stream).toList(), topK);
    }
}

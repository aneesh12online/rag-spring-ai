package com.example.harborline.advanced;

import com.example.harborline.common.Article;
import com.example.harborline.common.HelpCenter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;

/** Small-to-big: the search finds small chunks, the model reads the complete articles they come from. */
class ParentDocuments implements DocumentPostProcessor {

    private final Map<String, Article> articles =
            HelpCenter.articles().stream().collect(Collectors.toMap(Article::id, a -> a));
    private final int maxParents;

    ParentDocuments(int maxParents) {
        this.maxParents = maxParents;
    }

    @Override
    public List<Document> process(Query query, List<Document> chunks) {
        List<Document> parents = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Document chunk : chunks) {
            String id = (String) chunk.getMetadata().get("articleId");
            if (parents.size() < maxParents && seen.add(id)) {
                parents.add(chunk.mutate().text(articles.get(id).markdown()).build());
            }
        }
        return parents;
    }
}

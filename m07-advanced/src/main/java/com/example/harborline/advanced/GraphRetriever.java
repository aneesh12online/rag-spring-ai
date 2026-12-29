package com.example.harborline.advanced;

import com.example.harborline.common.Article;
import com.example.harborline.common.HelpCenter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;

/** First the vector store, then one step through the graph. */
class GraphRetriever implements DocumentRetriever {

    private final DocumentRetriever start;
    private final ConceptGraph graph;
    private final Map<String, Article> articles =
            HelpCenter.articles().stream().collect(Collectors.toMap(Article::id, a -> a));

    GraphRetriever(DocumentRetriever start, ConceptGraph graph) {
        this.start = start;
        this.graph = graph;
    }

    @Override
    public List<Document> retrieve(Query query) {
        List<Document> found = new ArrayList<>(start.retrieve(query));
        List<String> ids = found.stream().map(d -> (String) d.getMetadata().get("articleId")).distinct().toList();
        for (var neighbour : graph.neighbours(ids, 2)) {
            Article article = articles.get(neighbour.articleId());
            if (article.audience().equals("public")) { // the graph needs the same access rules as the store
                found.add(Document.builder()
                        .text("(connected through: " + neighbour.via() + ")\n" + article.markdown())
                        .metadata(Map.of("articleId", article.id(), "title", article.title(), "via", neighbour.via()))
                        .build());
            }
        }
        return found;
    }
}

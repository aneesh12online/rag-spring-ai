package com.example.harborline.capstone;

import com.example.harborline.common.RankFusion;
import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Vector search, keyword search, fusion and reranking behind one interface.
 * The reranker works here and not as a post-processor, because here it gets the completed question.
 */
@Component
class KnowledgeRetriever implements DocumentRetriever {

    /** Key in the query context: which audiences the user may read. */
    static final String AUDIENCES = "harborline.audiences";

    private static final String KEYWORD_SQL = """
            with q as (
                select replace(plainto_tsquery('english', :text)::text, '&', '|')::tsquery as words
            )
            select id::text, content, metadata::text,
                   ts_rank_cd(to_tsvector('english', content), q.words, 1)
                   + case when :code <> '' and content ilike '%' || :code || '%' then 1 else 0 end as score
            from vector_store, q
            where metadata ->> 'audience' in (:audiences)
              and (to_tsvector('english', content) @@ q.words
                   or (:code <> '' and content ilike '%' || :code || '%'))
            order by score desc
            limit 15
            """;

    private final VectorStore vectorStore;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final CrossEncoderReranker reranker;

    KnowledgeRetriever(VectorStore vectorStore, JdbcClient jdbc, JsonMapper json, CrossEncoderReranker reranker) {
        this.vectorStore = vectorStore;
        this.jdbc = jdbc;
        this.json = json;
        this.reranker = reranker;
    }

    @Override
    public List<Document> retrieve(Query query) {
        if (!(query.context().get(AUDIENCES) instanceof List<?> audiences) || audiences.isEmpty()) {
            throw new IllegalStateException("No access rules in the query"); // an error is better than a leak
        }
        List<Document> candidates = RankFusion.fuse(
                List.of(byMeaning(query.text(), List.copyOf(audiences)), byWords(query.text(), audiences)), 15);
        return reranker.process(query, candidates);
    }

    private List<Document> byMeaning(String text, List<Object> audiences) {
        return vectorStore.similaritySearch(SearchRequest.builder().query(text).topK(15)
                .filterExpression(new FilterExpressionBuilder().in("audience", audiences).build()).build());
    }

    private List<Document> byWords(String text, List<?> audiences) {
        return jdbc.sql(KEYWORD_SQL).param("text", text).param("code", ExactTerm.in(text)).param("audiences", audiences)
                .query((row, n) -> Document.builder().id(row.getString("id")).text(row.getString("content"))
                        .metadata(json.readValue(row.getString("metadata"), new TypeReference<Map<String, Object>>() { }))
                        .score(row.getDouble("score")).build())
                .list();
    }
}

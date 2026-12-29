package com.example.harborline.hybrid;

import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Full-text search in the table of the vector store. */
@Component
class KeywordRetriever implements DocumentRetriever {

    /**
     * A question has words that no article contains, so the words are joined with OR.
     * Exact terms such as HL-4012 are searched as they are, because the text search would take them apart.
     */
    private static final String SQL = """
            with q as (
                select replace(plainto_tsquery('english', :text)::text, '&', '|')::tsquery as words
            )
            select id::text, content, metadata::text,
                   ts_rank_cd(to_tsvector('english', content), q.words, 1)
                   + case when :code <> '' and content ilike '%' || :code || '%' then 1 else 0 end as score
            from vector_store, q
            where metadata ->> 'audience' = 'public'
              and (to_tsvector('english', content) @@ q.words
                   or (:code <> '' and content ilike '%' || :code || '%'))
            order by score desc
            limit :limit
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    KeywordRetriever(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<Document> retrieve(Query query) {
        return jdbc.sql(SQL)
                .param("text", query.text())
                .param("code", ExactTerm.in(query.text()))
                .param("limit", 20)
                .query((row, n) -> Document.builder()
                        .id(row.getString("id"))
                        .text(row.getString("content"))
                        .metadata(json.readValue(row.getString("metadata"), new TypeReference<Map<String, Object>>() { }))
                        .score(row.getDouble("score"))
                        .build())
                .list();
    }
}

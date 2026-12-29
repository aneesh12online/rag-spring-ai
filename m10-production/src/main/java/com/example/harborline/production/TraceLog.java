package com.example.harborline.production;

import java.util.List;
import org.springframework.ai.document.Document;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** One row for every answer: what was asked, which chunks were used and what the user thought of it. */
@Repository
class TraceLog {

    private final JdbcClient jdbc;

    TraceLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    long save(String username, String question, String answer, String outcome, List<Document> sources) {
        String chunks = String.join(",", sources.stream()
                .map(d -> d.getMetadata().get("articleId") + "#" + d.getMetadata().get("chunk")
                        + ":" + Math.round(d.getScore() * 100)).toList());
        var key = new GeneratedKeyHolder();
        jdbc.sql("""
                insert into rag_trace (username, question, answer, outcome, chunks)
                values (?, ?, ?, ?, ?)
                """)
                .params(username, question, answer, outcome, chunks).update(key, "id");
        return key.getKey().longValue();
    }

    /** Only the person who asked may rate the answer. */
    boolean feedback(String username, long id, boolean helpful) {
        return jdbc.sql("update rag_trace set helpful = ? where id = ? and username = ?")
                .params(helpful, id, username).update() == 1;
    }

    /** Questions without a good answer: the list of articles that somebody should write. */
    List<String> openQuestions() {
        return jdbc.sql("""
                select question from rag_trace
                where outcome in ('no_sources', 'declined') or helpful = false
                group by question order by count(*) desc, max(created_at) desc limit 50
                """).query(String.class).list();
    }
}

package com.example.harborline.capstone;

import com.example.harborline.common.Article;
import com.example.harborline.common.HelpCenter;
import com.example.harborline.common.SectionSplitter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Brings the store up to date at startup: only changed articles are embedded again. */
@Component
class KnowledgeSync implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeSync.class);

    private final VectorStore vectorStore;
    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;
    private final SectionSplitter splitter = new SectionSplitter();

    KnowledgeSync(VectorStore vectorStore, JdbcClient jdbc, TransactionTemplate transaction) {
        this.vectorStore = vectorStore;
        this.jdbc = jdbc;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.sql("""
                create index if not exists vector_store_words
                on vector_store using gin (to_tsvector('english', content))
                """).update();
        log.info("{} articles changed", sync(HelpCenter.articles()));
    }

    int sync(List<Article> articles) {
        Map<String, Integer> known = new HashMap<>();
        jdbc.sql("select article_id, fingerprint from article_state")
                .query(row -> { known.put(row.getString(1), row.getInt(2)); });
        int changed = 0;
        for (Article article : articles) {
            Integer before = known.remove(article.id());
            if (before == null || before != article.hashCode()) {
                transaction.executeWithoutResult(status -> replace(article));
                changed++;
            }
        }
        for (String gone : known.keySet()) {
            transaction.executeWithoutResult(status -> remove(gone));
            changed++;
        }
        return changed;
    }

    private void replace(Article article) {
        remove(article.id());
        List<Document> chunks = splitter.split(article);
        vectorStore.add(chunks);
        jdbc.sql("insert into article_state (article_id, fingerprint) values (?, ?)")
                .params(article.id(), article.hashCode()).update();
    }

    private void remove(String articleId) {
        // two instances that start together take turns; the lock ends with the transaction
        jdbc.sql("select pg_advisory_xact_lock(4711)").query((row, n) -> 0).single();
        vectorStore.delete(new FilterExpressionBuilder().eq("articleId", articleId).build());
        jdbc.sql("delete from article_state where article_id = ?").param(articleId).update();
    }
}

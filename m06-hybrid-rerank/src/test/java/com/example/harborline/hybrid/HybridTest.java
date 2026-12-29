package com.example.harborline.hybrid;

import com.example.harborline.common.GoldenSet;
import com.example.harborline.common.MiniLm;
import com.example.harborline.common.RetrievalMetrics;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@SpringBootTest(properties = "spring.ai.model.chat=none")
@Import(TestInfrastructure.class)
class HybridTest {

    @Autowired
    KeywordRetriever keyword;
    @Autowired
    HybridRetriever hybrid;
    @Autowired
    VectorStore vectorStore;
    @Autowired
    JdbcClient jdbc;

    @Test
    void exact_terms() {
        assertThat(ExactTerm.in("agent reports HL-5103")).isEqualTo("HL-5103");
        assertThat(ExactTerm.in("Harborline-Signature header")).isEqualTo("Harborline-Signature");
        assertThat(ExactTerm.in("the pg_dump hook")).isEqualTo("pg\\_dump");
        assertThat(ExactTerm.in("How does a bare-metal restore work?")).isEmpty();
    }

    @Test
    void the_code_is_found_and_internal_articles_are_not() {
        List<Document> hits = keyword.retrieve(new Query("What does HL-4012 mean?"));
        assertThat(hits.getFirst().getMetadata()).containsEntry("articleId", "error-hl-4012");
        assertThat(hits).noneMatch(d -> d.getMetadata().get("audience").equals("internal"));
    }

    /** Why the query uses OR: the function that looks right finds nothing for a normal question. */
    @Test
    void with_and_a_natural_question_finds_nothing() {
        int found = jdbc.sql("""
                        select count(*) from vector_store
                        where to_tsvector('english', content) @@ websearch_to_tsquery('english', ?)""")
                .param("I deleted a spreadsheet by accident last week, how do I get it back?")
                .query(Integer.class).single();
        assertThat(found).isZero();
    }

    @Test
    void quality_on_the_golden_set() {
        var cases = GoldenSet.answerable();
        var meaning = RetrievalMetrics.of(cases, ids(VectorStoreDocumentRetriever.builder().vectorStore(vectorStore).topK(20)
                .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build()).build()));
        System.out.println("QUALITY vector  " + meaning);
        var words = RetrievalMetrics.of(cases, ids(keyword));
        var both = RetrievalMetrics.of(cases, ids(hybrid));
        System.out.println("QUALITY keyword " + words);
        System.out.println("QUALITY hybrid  " + both);
        assertThat(both.recallAt5()).isGreaterThan(Math.max(meaning.recallAt5(), words.recallAt5()));
    }

    @Test
    void the_reranker_reorders_and_drops() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://rerank/v1/rerank")).andExpect(jsonPath("$.query").value("q"))
                .andRespond(withSuccess("""
                        {"results":[{"index":0,"relevance_score":0.2},{"index":1,"relevance_score":0.9},
                                    {"index":2,"relevance_score":0.0001}]}""", MediaType.APPLICATION_JSON));
        var reranker = new CrossEncoderReranker(builder, "http://rerank", 5, 0.005);

        var result = reranker.process(new Query("q"), List.of(new Document("a"), new Document("b"), new Document("c")));

        assertThat(result).extracting(Document::getText).containsExactly("b", "a");
        assertThat(result.getFirst().getScore()).isEqualTo(0.9);
    }

    @Test
    void without_the_reranker_the_search_order_stays() {
        var builder = RestClient.builder();
        MockRestServiceServer.bindTo(builder).build().expect(requestTo("http://rerank/v1/rerank"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        var reranker = new CrossEncoderReranker(builder, "http://rerank", 2, 0.005);
        assertThat(reranker.process(new Query("q"), List.of(new Document("a"), new Document("b"), new Document("c"))))
                .extracting(Document::getText).containsExactly("a", "b");
    }

    @Test
    void the_compressor_keeps_the_sentence_that_matters() {
        var compressor = new SentenceCompressor(MiniLm.create(), 2);
        Document invoice = new Document("""
                Invoices and payment methods > Failed payments
                If a payment fails, we try again after three, seven and fourteen days. After the third failed attempt \
                the account is suspended. Backups stop, but nothing is deleted for 30 days.""");
        String text = compressor.process(new Query("How often do you retry a payment that failed?"), List.of(invoice))
                .getFirst().getText();
        assertThat(text).contains("three, seven and fourteen days").doesNotContain("Backups stop");
    }

    private static Function<String, List<String>> ids(DocumentRetriever retriever) {
        return question -> retriever.retrieve(new Query(question)).stream()
                .map(d -> (String) d.getMetadata().get("articleId")).toList();
    }
}

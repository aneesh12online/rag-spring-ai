package com.example.harborline.stores;

import com.example.harborline.common.MiniLm;
import com.example.harborline.common.SectionSplitter;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.EmbeddedDocument;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** What our application expects from any store. Every store has a subclass that provides the real thing. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class VectorStoreContract {

    static final EmbeddingModel MODEL = MiniLm.create();

    VectorStore store;

    abstract VectorStore create() throws Exception;

    @BeforeAll
    void fill() throws Exception {
        store = create();
        store.add(SectionSplitter.helpCenter());
        // some stores show new documents only after a moment
        await().atMost(Duration.ofSeconds(20)).until(() -> !search("signature", 5, "articleId == 'webhooks'").isEmpty());
    }

    @Test
    void finds_the_right_article() {
        assertThat(search("Can you send my data on a hard drive?", 3, null).getFirst().getMetadata())
                .containsEntry("articleId", "restore-drive");
    }

    @Test
    void scores_are_similarities_best_first() {
        assertThat(search("cancel my subscription", 5, null)).extracting(Document::getScore)
                .isSortedAccordingTo((a, b) -> Double.compare(b, a)).allMatch(s -> s > 0 && s <= 1);
    }

    @Test
    void filters() {
        assertThat(search("release a vault lock", 10, "audience == 'internal'")).isNotEmpty()
                .allMatch(d -> d.getMetadata().get("audience").equals("internal"));
        assertThat(search("schedule of the agent", 10, "version >= 4 && audience == 'public'")).isNotEmpty()
                .noneMatch(d -> d.getMetadata().get("articleId").equals("legacy-v3-agent"));
        assertThat(search("schedule", 10, "articleId in ['schedule', 'legacy-v3-agent']")).isNotEmpty()
                .allMatch(d -> List.of("schedule", "legacy-v3-agent").contains(d.getMetadata().get("articleId")));
    }

    @Test
    void the_same_id_replaces_a_document_and_a_filter_deletes() {
        String id = "11111111-1111-1111-1111-111111111111";
        store.add(List.of(note(id, "The canteen opens at noon.")));
        store.add(List.of(note(id, "The canteen opens at eleven.")));
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(search("canteen", 5, "articleId == 'note'")).singleElement()
                        .extracting(Document::getText).asString().contains("eleven"));

        store.delete("articleId == 'note'");
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(search("canteen", 5, "articleId == 'note'")).isEmpty());
    }

    @Test
    void embeddings_computed_elsewhere() {
        assumeFalse(store instanceof SimpleVectorStore, "SimpleVectorStore has no upsert");
        Document document = note("22222222-2222-2222-2222-222222222222", "Parking is free after six.");
        float[] vector = MODEL.embed(document.getText());
        store.upsert(List.of(new EmbeddedDocument(document, vector)));
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(store.similaritySearch(vector, SearchRequest.builder().topK(1).build()))
                        .singleElement().extracting(Document::getText).isEqualTo(document.getText()));
        store.delete(List.of(document.getId()));
    }

    private static Document note(String id, String text) {
        return Document.builder().id(id).text(text)
                .metadata(Map.of("articleId", "note", "audience", "public", "version", 4)).build();
    }

    List<Document> search(String query, int topK, String filter) {
        var request = SearchRequest.builder().query(query).topK(topK);
        return store.similaritySearch((filter == null ? request : request.filterExpression(filter)).build());
    }
}

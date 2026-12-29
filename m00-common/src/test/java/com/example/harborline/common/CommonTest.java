package com.example.harborline.common;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CommonTest {

    @Test
    void reads_all_articles() {
        assertThat(HelpCenter.articles()).hasSize(33)
                .filteredOn(a -> a.audience().equals("internal")).hasSize(2);
    }

    @Test
    void every_golden_case_points_to_existing_articles() {
        Set<String> ids = HelpCenter.articles().stream().map(Article::id).collect(Collectors.toSet());
        assertThat(GoldenSet.all()).hasSize(40).allSatisfy(c -> assertThat(ids).containsAll(c.relevant()));
    }

    @Test
    void the_expected_text_really_is_in_a_relevant_article() {
        var text = HelpCenter.articles().stream().collect(Collectors.toMap(Article::id, Article::markdown));
        assertThat(GoldenSet.answerable()).allSatisfy(c -> assertThat(c.relevant())
                .anySatisfy(id -> assertThat(c.mustContain()).anySatisfy(t -> assertThat(text.get(id)).containsIgnoringCase(t))));
    }

    @Test
    void metrics() {
        List<String> ranked = List.of("a", "b", "c");
        assertThat(RetrievalMetrics.recall(ranked, Set.of("b", "x"), 5)).isEqualTo(0.5);
        assertThat(RetrievalMetrics.reciprocalRank(ranked, Set.of("b"))).isEqualTo(0.5);
        assertThat(RetrievalMetrics.ndcg(ranked, Set.of("a"), 5)).isEqualTo(1.0);
        assertThat(RetrievalMetrics.ndcg(ranked, Set.of("b"), 5)).isCloseTo(0.63, within(0.01));
    }

    @Test
    void related_sentences_have_similar_embeddings() {
        var model = MiniLm.create();
        float[] a = model.embed("How do I get a deleted file back?");
        float[] b = model.embed("Restoring files from a backup");
        float[] c = model.embed("Invoices are sent on the first day of the month");
        assertThat(a).hasSize(384);
        double near = Vectors.cosine(a, b);
        double far = Vectors.cosine(a, c);
        assertThat(near).isGreaterThan(far + 0.2);
    }

    @Test
    void chunks_know_where_they_come_from_and_keep_their_ids() {
        List<Document> chunks = SectionSplitter.helpCenter();
        assertThat(chunks).hasSizeGreaterThan(80).allSatisfy(c -> assertThat(c.getMetadata()).containsKeys("articleId", "audience"));
        assertThat(chunks.stream().map(Document::getId)).doesNotHaveDuplicates()
                .containsExactlyElementsOf(SectionSplitter.helpCenter().stream().map(Document::getId).toList());
        assertThat(chunks.getFirst().getText()).startsWith("API keys and limits\n");
    }

    @Test
    void bm25_finds_exact_codes_and_fusion_prefers_documents_in_both_lists() {
        var index = new Bm25Index(SectionSplitter.helpCenter());
        assertThat(index.search("HL-4021", 5).getFirst().getMetadata()).containsEntry("articleId", "error-hl-4021");
        Document a = new Document("a"), b = new Document("b"), c = new Document("c");
        assertThat(RankFusion.fuse(List.of(List.of(a, b), List.of(c, b)), 3)).first()
                .extracting(Document::getText).isEqualTo("b");
    }
}

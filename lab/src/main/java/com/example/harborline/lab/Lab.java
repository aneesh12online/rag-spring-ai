package com.example.harborline.lab;

import com.example.harborline.common.Article;
import com.example.harborline.common.Bm25Index;
import com.example.harborline.common.GoldenSet;
import com.example.harborline.common.HelpCenter;
import com.example.harborline.common.MiniLm;
import com.example.harborline.common.RankFusion;
import com.example.harborline.common.RetrievalMetrics;
import com.example.harborline.common.SectionSplitter;
import com.example.harborline.common.Vectors;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.web.client.RestClient;

/** The experiments of Part 1. See the README for the commands. */
public class Lab {

    static final EmbeddingModel MODEL = MiniLm.create();

    public static void main(String[] args) {
        String url = System.getenv("RERANK_URL");
        if (url != null) { // only the reranker, it takes some minutes on a CPU
            rerank(url);
            return;
        }
        similarity();
        truncation();
        chunking();
        handbook();
        hybrid();
        thresholds();
    }

    /** Chapter 5: which sentences are close to each other? */
    static void similarity() {
        String query = "How do I get a deleted file back?";
        System.out.println("\n== Similarity to: " + query);
        for (String text : List.of(
                "Restoring files and folders",
                "You can bring back a file that was deleted.",
                "Deleted files are kept for 30 days.",
                "How do I delete a file?",
                "Wie bekomme ich eine gelöschte Datei zurück?",
                "Invoices are created on the first day of each month.",
                "HL-4012")) {
            System.out.printf("%.2f  %s%n", Vectors.cosine(MODEL.embed(query), MODEL.embed(text)), text);
        }
        System.out.println("-- error codes");
        for (String other : List.of("HL-4012", "HL-4021", "HL-5103")) {
            System.out.printf("HL-4012 vs %s: %.2f%n", other, Vectors.cosine(MODEL.embed("HL-4012"), MODEL.embed(other)));
        }
    }

    /** Chapter 5: a fact at the end of a long text disappears when the tokenizer cuts the text. */
    static void truncation() {
        String filler = "The agent sends changed blocks to the vault and writes a line to the log. ".repeat(9);
        String text = filler + "Schools and registered charities receive 30 percent off the Business plan.";
        String question = "Is there a discount for schools?";
        System.out.println("\n== Truncation");
        for (int max : new int[] {128, 256}) {
            EmbeddingModel model = MiniLm.create(max);
            System.out.printf("max %d tokens: %.2f%n", max, Vectors.cosine(model.embed(question), model.embed(text)));
        }
        System.out.printf("the last sentence alone: %.2f%n", Vectors.cosine(MODEL.embed(question),
                MODEL.embed("Schools and registered charities receive 30 percent off the Business plan.")));
    }

    /** Chapter 4: the same questions, the same model, different chunks. */
    static void chunking() {
        Map<String, List<Document>> strategies = new LinkedHashMap<>();
        strategies.put("whole article", HelpCenter.articles().stream().map(a -> plain(a, a.markdown())).toList());
        for (int size : new int[] {30, 60, 120, 200}) {
            strategies.put(size + " tokens", tokens(size, 0));
        }
        strategies.put("60 tokens, overlap 15", tokens(60, 15));
        strategies.put("section", SectionSplitter.helpCenter().stream()
                .map(d -> d.mutate().text(d.getText().substring(d.getText().indexOf('\n') + 1)).build()).toList());
        strategies.put("section with title", SectionSplitter.helpCenter());
        System.out.println("\n== Chunking");
        strategies.forEach((name, chunks) -> {
            double words = chunks.stream().mapToInt(d -> d.getText().split("\\s+").length).average().orElse(0);
            System.out.printf("%-24s %4d chunks %4.0f words  %s%n", name, chunks.size(), words,
                    RetrievalMetrics.of(GoldenSet.answerable(), ids(vectorSearch(chunks))));
        });
    }

    /**
     * Chapter 4: all articles in one long document, as in a PDF manual. The context has room for 300 words.
     * Does it contain the sentence with the answer?
     */
    static void handbook() {
        String manual = String.join("\n\n", HelpCenter.articles().stream().map(Article::markdown).toList());
        Document whole = new Document(manual);
        Map<String, List<Document>> strategies = new LinkedHashMap<>();
        for (int[] c : new int[][] {{30, 0}, {60, 0}, {60, 15}, {120, 0}, {120, 30}, {200, 0}, {200, 40}, {400, 0}, {800, 0}}) {
            strategies.put(c[0] + " tokens, overlap " + c[1], TokenTextSplitter.builder().withChunkSize(c[0])
                    .withChunkOverlap(c[1]).withMinChunkSizeChars(40).build().split(whole));
        }
        strategies.put("section with title", SectionSplitter.helpCenter());
        Map<String, String> articles = new LinkedHashMap<>();
        HelpCenter.articles().forEach(a -> articles.put(a.id(), a.markdown()));
        System.out.println("\n== One long manual, 300 words of context");
        strategies.forEach((name, chunks) -> {
            var search = vectorSearch(chunks);
            int found = 0;
            for (var c : GoldenSet.answerable()) {
                StringBuilder context = new StringBuilder();
                for (Document d : search.apply(c.question())) {
                    if (context.toString().split("\\s+").length + d.getText().split("\\s+").length > 300 && !context.isEmpty()) {
                        break;
                    }
                    context.append(d.getText()).append('\n');
                }
                boolean hit = c.relevant().stream().anyMatch(id -> c.mustContain().stream()
                        .anyMatch(t -> evidence(articles.get(id), t).map(e -> flat(context).contains(e)).orElse(false)));
                found += hit ? 1 : 0;
            }
            System.out.printf("%-26s %4d chunks  answer in context: %d of 35%n", name, chunks.size(), found);
        });
    }

    /** The answer with 20 characters on both sides, so that a "30" from another article does not count. */
    private static Optional<String> evidence(String article, String answer) {
        String text = flat(article);
        int at = text.indexOf(answer.toLowerCase());
        return at < 0 ? Optional.empty() : Optional.of(
                text.substring(Math.max(0, at - 20), Math.min(text.length(), at + answer.length() + 20)));
    }

    private static String flat(CharSequence text) {
        return text.toString().toLowerCase().replaceAll("\\s+", " ");
    }

    /** Chapter 8: a cross-encoder puts the 20 best candidates into a new order. */
    static void rerank(String url) {
        var http = RestClient.create(url);
        List<Document> chunks = SectionSplitter.helpCenter();
        var vector = vectorSearch(chunks);
        Bm25Index index = new Bm25Index(chunks);
        Function<String, List<Document>> hybrid = q -> RankFusion.fuse(List.of(vector.apply(q), index.search(q, 20)), 20);
        long[] nanos = {0};
        Function<String, List<Document>> reranked = q -> {
            List<Document> candidates = hybrid.apply(q);
            long start = System.nanoTime();
            var response = http.post().uri("/v1/rerank").body(Map.of("query", q,
                    "documents", candidates.stream().map(Document::getText).toList())).retrieve().body(Map.class);
            nanos[0] += System.nanoTime() - start;
            return ((List<Map<String, Object>>) response.get("results")).stream()
                    .sorted(Comparator.comparingDouble((Map<String, Object> r) -> ((Number) r.get("relevance_score")).doubleValue()).reversed())
                    .map(r -> candidates.get((int) r.get("index")).mutate()
                            .score(((Number) r.get("relevance_score")).doubleValue()).build()).toList();
        };
        System.out.println("\n== Reranking");
        Map<String, List<Document>> cache = new LinkedHashMap<>();
        Function<String, List<Document>> once = q -> cache.computeIfAbsent(q, reranked);
        System.out.println("vector            " + RetrievalMetrics.of(GoldenSet.answerable(), ids(vector)));
        System.out.println("hybrid            " + RetrievalMetrics.of(GoldenSet.answerable(), ids(hybrid)));
        System.out.println("hybrid + reranker " + RetrievalMetrics.of(GoldenSet.answerable(), ids(once)));
        System.out.printf("%.0f ms per question%n", nanos[0] / 1e6 / cache.size());
        for (var c : GoldenSet.all()) {
            Document best = once.apply(c.question()).getFirst();
            System.out.printf("%.3f  %-10s %s -> %s%n", best.getScore(), c.kind(), c.question(), best.getMetadata().get("articleId"));
        }
    }

    /** Chapter 7: vector search, keyword search and both together, by kind of question. */
    static void hybrid() {
        List<Document> chunks = SectionSplitter.helpCenter();
        Function<String, List<Document>> vector = vectorSearch(chunks);
        Bm25Index index = new Bm25Index(chunks);
        Function<String, List<Document>> keyword = q -> index.search(q, 20);
        Function<String, List<Document>> both = q -> RankFusion.fuse(List.of(vector.apply(q), keyword.apply(q)), 20);
        System.out.println("\n== Hybrid search");
        for (String kind : List.of("paraphrase", "keyword", "fact", "multi", "all")) {
            var cases = GoldenSet.answerable().stream().filter(c -> kind.equals("all") || c.kind().equals(kind)).toList();
            System.out.printf("%-10s %2d  vector  %s%n", kind, cases.size(), RetrievalMetrics.of(cases, ids(vector)));
            System.out.printf("%-10s %2d  keyword %s%n", kind, cases.size(), RetrievalMetrics.of(cases, ids(keyword)));
            System.out.printf("%-10s %2d  hybrid  %s%n", kind, cases.size(), RetrievalMetrics.of(cases, ids(both)));
        }
    }

    /** Chapter 7: can a threshold separate questions with an answer from questions without one? */
    static void thresholds() {
        var search = vectorSearch(SectionSplitter.helpCenter());
        System.out.println("\n== Best score per question");
        GoldenSet.all().stream().filter(c -> c.kind().equals("none") || c.kind().equals("keyword") || c.kind().equals("paraphrase"))
                .map(c -> "%.2f  %-10s %s".formatted(search.apply(c.question()).getFirst().getScore(), c.kind(), c.question()))
                .sorted(Comparator.reverseOrder()).forEach(System.out::println);
        for (double t : new double[] {0.2, 0.3, 0.4, 0.5, 0.6}) {
            long lost = GoldenSet.answerable().stream().filter(c -> search.apply(c.question()).getFirst().getScore() < t).count();
            long stopped = GoldenSet.all().stream().filter(c -> !c.answerable())
                    .filter(c -> search.apply(c.question()).getFirst().getScore() < t).count();
            System.out.printf("threshold %.1f: %d of 35 good questions lost, %d of 5 others stopped%n", t, lost, stopped);
        }
    }

    // --- helpers

    static Document plain(Article article, String text) {
        return Document.builder().text(text).metadata("articleId", article.id()).build();
    }

    static List<Document> tokens(int size, int overlap) {
        var splitter = TokenTextSplitter.builder().withChunkSize(size).withChunkOverlap(overlap)
                .withMinChunkSizeChars(40).build();
        return HelpCenter.articles().stream()
                .flatMap(a -> splitter.split(plain(a, a.markdown())).stream()).toList();
    }

    /** Exact search: compares the question with every chunk. */
    static Function<String, List<Document>> vectorSearch(List<Document> chunks) {
        List<float[]> vectors = MODEL.embed(chunks.stream().map(Document::getText).toList());
        Map<String, List<Document>> cache = new LinkedHashMap<>();
        return question -> cache.computeIfAbsent(question, q -> {
            float[] v = MODEL.embed(q);
            return IntStream.range(0, chunks.size())
                    .mapToObj(i -> chunks.get(i).mutate().score(Vectors.cosine(v, vectors.get(i))).build())
                    .sorted(Comparator.comparingDouble(Document::getScore).reversed())
                    .limit(20).toList();
        });
    }

    static Function<String, List<String>> ids(Function<String, List<Document>> search) {
        return question -> search.apply(question).stream().map(d -> (String) d.getMetadata().get("articleId")).toList();
    }
}

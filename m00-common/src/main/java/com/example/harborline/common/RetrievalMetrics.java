package com.example.harborline.common;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Metrics for a ranked list of article ids. All values are between 0 and 1. */
public record RetrievalMetrics(double hitAt1, double recallAt5, double mrr, double ndcgAt5) {

    /** Average over all questions. The function returns ids, best first; duplicates count once. */
    public static RetrievalMetrics of(List<GoldenSet.Case> cases, Function<String, List<String>> retriever) {
        double hit = 0, recall = 0, mrr = 0, ndcg = 0;
        for (GoldenSet.Case c : cases) {
            List<String> ranked = retriever.apply(c.question()).stream().distinct().toList();
            hit += recall(ranked, c.relevant(), 1) > 0 ? 1 : 0;
            recall += recall(ranked, c.relevant(), 5);
            mrr += reciprocalRank(ranked, c.relevant());
            ndcg += ndcg(ranked, c.relevant(), 5);
        }
        int n = cases.size();
        return new RetrievalMetrics(hit / n, recall / n, mrr / n, ndcg / n);
    }

    /** Which share of the relevant articles is among the first k? */
    public static double recall(List<String> ranked, Set<String> relevant, int k) {
        return (double) ranked.stream().limit(k).filter(relevant::contains).count() / relevant.size();
    }

    /** 1 if the first relevant article is on place 1, 1/2 on place 2, and so on. */
    public static double reciprocalRank(List<String> ranked, Set<String> relevant) {
        for (int i = 0; i < ranked.size(); i++) {
            if (relevant.contains(ranked.get(i))) {
                return 1.0 / (i + 1);
            }
        }
        return 0;
    }

    /** Rewards relevant articles near the top, compared with the best possible order. */
    public static double ndcg(List<String> ranked, Set<String> relevant, int k) {
        double gain = 0, ideal = 0;
        for (int i = 0; i < k; i++) {
            double discount = 1 / (Math.log(i + 2) / Math.log(2));
            if (i < ranked.size() && relevant.contains(ranked.get(i))) {
                gain += discount;
            }
            if (i < relevant.size()) {
                ideal += discount;
            }
        }
        return gain / ideal;
    }

    @Override
    public String toString() {
        return "hit@1 %.2f  recall@5 %.2f  MRR %.2f  nDCG@5 %.2f".formatted(hitAt1, recallAt5, mrr, ndcgAt5);
    }
}

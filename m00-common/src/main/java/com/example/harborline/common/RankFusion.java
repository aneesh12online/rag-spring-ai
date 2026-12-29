package com.example.harborline.common;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;

/** Reciprocal rank fusion: joins several rankings without comparing their scores. */
public final class RankFusion {

    /** The constant from the original paper. It keeps the first place from outweighing everything else. */
    private static final int K = 60;

    private RankFusion() {
    }

    public static List<Document> fuse(List<List<Document>> rankings, int topK) {
        Map<String, Document> documents = new LinkedHashMap<>();
        Map<String, Double> scores = new LinkedHashMap<>();
        for (List<Document> ranking : rankings) {
            for (int place = 0; place < ranking.size(); place++) {
                Document document = ranking.get(place);
                documents.putIfAbsent(document.getId(), document);
                scores.merge(document.getId(), 1.0 / (K + place + 1), Double::sum);
            }
        }
        return scores.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .limit(topK)
                .map(e -> documents.get(e.getKey()).mutate().score(e.getValue()).build())
                .toList();
    }
}

package com.example.harborline.common;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.ai.document.Document;

/** BM25 in memory, small enough to read. Use a search engine or a database for real data. */
public class Bm25Index {

    private static final double K1 = 1.2;
    private static final double B = 0.75;
    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}_-]+");

    private record Entry(Document document, Map<String, Integer> counts, int length) {
    }

    private final List<Entry> entries;
    private final Map<String, Integer> documentsWithTerm = new HashMap<>();
    private final double averageLength;

    public Bm25Index(List<Document> documents) {
        entries = documents.stream().map(document -> {
            Map<String, Integer> counts = new HashMap<>();
            String[] terms = terms(document.getText());
            for (String term : terms) {
                counts.merge(term, 1, Integer::sum);
            }
            counts.keySet().forEach(term -> documentsWithTerm.merge(term, 1, Integer::sum));
            return new Entry(document, counts, terms.length);
        }).toList();
        averageLength = entries.stream().mapToInt(Entry::length).average().orElse(1);
    }

    public List<Document> search(String query, int topK) {
        String[] terms = terms(query);
        return entries.stream()
                .map(e -> e.document().mutate().score(score(e, terms)).build())
                .filter(d -> d.getScore() > 0)
                .sorted(Comparator.comparingDouble(Document::getScore).reversed())
                .limit(topK).toList();
    }

    private double score(Entry entry, String[] terms) {
        double score = 0;
        for (String term : terms) {
            int count = entry.counts().getOrDefault(term, 0);
            int found = documentsWithTerm.getOrDefault(term, 0);
            // a rare word says more than a common one
            double rarity = Math.log(1 + (entries.size() - found + 0.5) / (found + 0.5));
            // repeated words count less and less, long texts get no bonus for being long
            double norm = K1 * (1 - B + B * entry.length() / averageLength);
            score += rarity * count * (K1 + 1) / (count + norm);
        }
        return score;
    }

    private static String[] terms(String text) {
        return NOT_A_WORD.splitAsStream(text.toLowerCase()).filter(t -> !t.isBlank()).toArray(String[]::new);
    }
}

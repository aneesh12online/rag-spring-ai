package com.example.harborline.hybrid;

import com.example.harborline.common.Vectors;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;

/** Keeps the sentences and table rows that are closest to the question. The first line, our title, always stays. */
class SentenceCompressor implements DocumentPostProcessor {

    private final EmbeddingModel embeddingModel;
    private final int sentencesPerDocument;

    SentenceCompressor(EmbeddingModel embeddingModel, int sentencesPerDocument) {
        this.embeddingModel = embeddingModel;
        this.sentencesPerDocument = sentencesPerDocument;
    }

    @Override
    public List<Document> process(Query query, List<Document> documents) {
        float[] question = embeddingModel.embed(query.text());
        return documents.stream().map(document -> compress(question, document)).toList();
    }

    private Document compress(float[] question, Document document) {
        String[] titleAndBody = document.getText().split("\n", 2);
        if (titleAndBody.length < 2) {
            return document;
        }
        List<String> sentences = List.of(titleAndBody[1].split("(?<=[.!?])\\s+|\n+"));
        List<float[]> vectors = embeddingModel.embed(sentences);
        String kept = IntStream.range(0, sentences.size()).boxed()
                .sorted(Comparator.comparingDouble(i -> -Vectors.cosine(question, vectors.get(i))))
                .limit(sentencesPerDocument)
                .sorted() // back into the order of the text
                .map(sentences::get)
                .collect(Collectors.joining(" "));
        return document.mutate().text(titleAndBody[0] + "\n" + kept).build();
    }
}

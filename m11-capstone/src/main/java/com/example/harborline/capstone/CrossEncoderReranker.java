package com.example.harborline.capstone;

import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Sends question and candidates to a reranker with a /v1/rerank endpoint, for example llama.cpp or vLLM. */
@Component
class CrossEncoderReranker implements DocumentPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(CrossEncoderReranker.class);

    private final RestClient http;
    private final int topK;
    private final double minimumScore;

    CrossEncoderReranker(RestClient.Builder builder,
                         @Value("${rerank.url:http://localhost:8082}") String url,
                         @Value("${rerank.top-k:5}") int topK,
                         @Value("${rerank.minimum-score:0.005}") double minimumScore) {
        this.http = builder.baseUrl(url).build();
        this.topK = topK;
        this.minimumScore = minimumScore;
    }

    record Request(String query, List<String> documents) {
    }

    record Response(List<Result> results) {
    }

    record Result(int index, double relevance_score) {
    }

    @Override
    public List<Document> process(Query query, List<Document> documents) {
        if (documents.isEmpty()) {
            return documents;
        }
        try {
            Response response = http.post().uri("/v1/rerank")
                    .body(new Request(query.text(), documents.stream().map(Document::getText).toList()))
                    .retrieve().body(Response.class);
            return response.results().stream()
                    .filter(r -> r.relevance_score() >= minimumScore)
                    .sorted(Comparator.comparingDouble(Result::relevance_score).reversed())
                    .limit(topK)
                    .map(r -> documents.get(r.index()).mutate().score(r.relevance_score()).build())
                    .toList();
        } catch (RestClientException e) {
            // an answer from a good order is better than no answer from a perfect one
            log.warn("Reranker not available, keeping the order of the search: {}", e.getMessage());
            return documents.stream().limit(topK).toList();
        }
    }
}

package com.example.harborline.common;

import java.util.Map;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.transformers.TransformersEmbeddingModel;

/** all-MiniLM-L6-v2 without Spring Boot, for experiments. Applications use minilm.properties instead. */
public final class MiniLm {

    private MiniLm() {
    }

    public static TransformersEmbeddingModel create() {
        return create(256);
    }

    public static TransformersEmbeddingModel create(int maxTokens) {
        try {
            var model = new TransformersEmbeddingModel(MetadataMode.NONE);
            model.setModelResource("classpath:/all-minilm-l6-v2-q.onnx");
            model.setTokenizerResource("classpath:/all-minilm-l6-v2-q-tokenizer.json");
            model.setTokenizerOptions(Map.of("truncation", "true", "padding", "true",
                    "maxLength", String.valueOf(maxTokens), "modelMaxLength", String.valueOf(maxTokens)));
            model.afterPropertiesSet();
            return model;
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load the embedding model", e);
        }
    }
}

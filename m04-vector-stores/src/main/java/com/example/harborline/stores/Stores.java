package com.example.harborline.stores;

import co.elastic.clients.transport.rest5_client.low_level.Rest5Client;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.elasticsearch.ElasticsearchVectorStore;
import org.springframework.ai.vectorstore.elasticsearch.ElasticsearchVectorStoreOptions;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.ai.vectorstore.redis.RedisVectorStore.MetadataField;
import org.springframework.jdbc.core.JdbcTemplate;
import redis.clients.jedis.RedisClient;

/** Four stores built by hand. With the starters, the same settings are properties. */
final class Stores {

    private Stores() {
    }

    /** A map in memory. For tests, demos and a few thousand chunks. */
    static SimpleVectorStore simple(EmbeddingModel model) {
        return SimpleVectorStore.builder(model).build();
    }

    static PgVectorStore postgres(JdbcTemplate jdbc, EmbeddingModel model) {
        return PgVectorStore.builder(jdbc, model)
                .dimensions(384)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .initializeSchema(true)
                .build();
    }

    /** Redis can only filter by fields that are part of the index. */
    static RedisVectorStore redis(RedisClient client, EmbeddingModel model) {
        return RedisVectorStore.builder(client, model)
                .indexName("help")
                .prefix("help:")
                .metadataFields(MetadataField.tag("tenant"), MetadataField.tag("audience"),
                        MetadataField.tag("articleId"), MetadataField.numeric("version"))
                .initializeSchema(true)
                .build();
    }

    static ElasticsearchVectorStore elasticsearch(Rest5Client client, EmbeddingModel model) {
        var options = new ElasticsearchVectorStoreOptions();
        options.setIndexName("help");
        options.setDimensions(384);
        return ElasticsearchVectorStore.builder(client, model)
                .options(options)
                .initializeSchema(true)
                .build();
    }
}

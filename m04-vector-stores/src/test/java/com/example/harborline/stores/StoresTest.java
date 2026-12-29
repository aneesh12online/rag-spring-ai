package com.example.harborline.stores;

import co.elastic.clients.transport.rest5_client.low_level.Rest5Client;
import java.net.URI;
import org.junit.jupiter.api.Nested;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import redis.clients.jedis.RedisClient;

/** The same tests against four stores. */
class StoresTest {

    @Nested
    class Simple extends VectorStoreContract {
        @Override
        VectorStore create() {
            return Stores.simple(MODEL);
        }
    }

    @Nested
    class Postgres extends VectorStoreContract {
        @Override
        VectorStore create() throws Exception {
            var postgres = new PostgreSQLContainer(DockerImageName.parse("pgvector/pgvector:pg17")
                    .asCompatibleSubstituteFor("postgres"));
            postgres.start();
            var dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
            var store = Stores.postgres(new JdbcTemplate(dataSource), MODEL);
            store.afterPropertiesSet();
            return store;
        }
    }

    @Nested
    class Redis extends VectorStoreContract {
        @Override
        VectorStore create() {
            var redis = new GenericContainer<>("redis:8").withExposedPorts(6379);
            redis.start();
            var store = Stores.redis(RedisClient.builder()
                    .hostAndPort(redis.getHost(), redis.getMappedPort(6379)).build(), MODEL);
            store.afterPropertiesSet();
            return store;
        }
    }

    @Nested
    class Elasticsearch extends VectorStoreContract {
        @Override
        VectorStore create() {
            var elastic = new ElasticsearchContainer(DockerImageName.parse("elasticsearch:9.4.2")
                    .asCompatibleSubstituteFor("docker.elastic.co/elasticsearch/elasticsearch"))
                    .withEnv("xpack.security.enabled", "false")
                    .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m");
            elastic.start();
            var store = Stores.elasticsearch(
                    Rest5Client.builder(URI.create("http://" + elastic.getHttpHostAddress())).build(), MODEL);
            store.afterPropertiesSet();
            return store;
        }
    }
}

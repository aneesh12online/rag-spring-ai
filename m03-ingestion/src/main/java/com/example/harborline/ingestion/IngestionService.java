package com.example.harborline.ingestion;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Load: keeps the vector store equal to the sources, however often it runs. */
@Service
class IngestionService {

    enum Result { ADDED, UPDATED, UNCHANGED, REMOVED }

    /** Part of the hash. Raise it after a change to the splitter or the embedding model. */
    private static final String PIPELINE = "v1";

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final SourceReader reader;
    private final VectorStore vectorStore;
    private final JdbcClient jdbc;

    IngestionService(SourceReader reader, VectorStore vectorStore, JdbcClient jdbc) {
        this.reader = reader;
        this.vectorStore = vectorStore;
        this.jdbc = jdbc;
    }

    @Transactional
    public Result ingest(String source, byte[] content, String audience) {
        String hash = hash(content, audience);
        String known = jdbc.sql("select hash from ingested_source where source = ? for update")
                .param(source).query(String.class).optional().orElse(null);
        if (hash.equals(known)) {
            return Result.UNCHANGED;
        }
        List<Document> raw = reader.read(source, new ByteArrayResource(content));
        List<Document> chunks = IntStream.range(0, raw.size())
                .mapToObj(i -> SourceReader.withSource(raw.get(i), source, i, Map.of("audience", audience)))
                .toList();
        if (chunks.isEmpty()) {
            throw new IllegalStateException("No text found in " + source + ". Is it a scanned document?");
        }
        deleteChunks(source); // the new version may have fewer chunks than the old one
        vectorStore.add(chunks);
        jdbc.sql("""
                insert into ingested_source (source, hash, chunks) values (?, ?, ?)
                on conflict (source) do update
                set hash = excluded.hash, chunks = excluded.chunks, updated_at = now()
                """).params(source, hash, chunks.size()).update();
        log.info("{}: {} chunks", source, chunks.size());
        return known == null ? Result.ADDED : Result.UPDATED;
    }

    @Transactional
    public Result remove(String source) {
        deleteChunks(source);
        jdbc.sql("delete from ingested_source where source = ?").param(source).update();
        return Result.REMOVED;
    }

    List<String> sources() {
        return jdbc.sql("select source from ingested_source order by source").query(String.class).list();
    }

    private void deleteChunks(String source) {
        // the builder escapes the name, a filter text put together with + would not
        vectorStore.delete(new FilterExpressionBuilder().eq("source", source).build());
    }

    private static String hash(byte[] content, String audience) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((PIPELINE + audience).getBytes());
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

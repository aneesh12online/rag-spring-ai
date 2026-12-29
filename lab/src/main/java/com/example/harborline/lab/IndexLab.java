package com.example.harborline.lab;

import com.pgvector.PGvector;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

/**
 * The experiment of Chapter 6: exact search against an HNSW index with 50,000 made-up vectors.
 * Needs PostgreSQL with pgvector: docker compose up -d
 */
public class IndexLab {

    static final int ROWS = 50_000;
    static final int DIMENSIONS = 384;
    static final int QUERIES = 100;

    public static void main(String[] args) throws Exception {
        String url = System.getenv().getOrDefault("PG_URL", "jdbc:postgresql://localhost:5433/harborline");
        try (Connection db = DriverManager.getConnection(url, "harborline", "harborline"); Statement sql = db.createStatement()) {
            sql.execute("CREATE EXTENSION IF NOT EXISTS vector");
            PGvector.addVectorType(db);
            sql.execute("DROP TABLE IF EXISTS lab");
            sql.execute("CREATE TABLE lab (id int PRIMARY KEY, tenant int, embedding vector(" + DIMENSIONS + "))");
            Random random = new Random(42);
            float[][] topics = new float[500][];
            for (int i = 0; i < topics.length; i++) {
                topics[i] = noise(random, new float[DIMENSIONS], 1);
            }
            db.setAutoCommit(false);
            try (PreparedStatement insert = db.prepareStatement("INSERT INTO lab VALUES (?, ?, ?)")) {
                for (int i = 0; i < ROWS; i++) {
                    insert.setInt(1, i);
                    insert.setInt(2, i % 100);
                    insert.setObject(3, new PGvector(noise(random, topics[random.nextInt(topics.length)], 2.5f)));
                    insert.addBatch();
                    if (i % 1000 == 999) {
                        insert.executeBatch();
                    }
                }
            }
            db.commit();
            db.setAutoCommit(true);
            List<PGvector> queries = new ArrayList<>();
            for (int i = 0; i < QUERIES; i++) {
                queries.add(new PGvector(noise(random, topics[random.nextInt(topics.length)], 2.5f)));
            }
            sql.execute("SET max_parallel_workers_per_gather = 0");
            run(db, queries, "", null);
            List<List<Integer>> exact = run(db, queries, "", null);
            sql.execute("SET maintenance_work_mem = '1GB'");
            long start = System.nanoTime();
            sql.execute("CREATE INDEX ON lab USING hnsw (embedding vector_cosine_ops)");
            System.out.printf("index built in %.0f s%n", (System.nanoTime() - start) / 1e9);
            for (int ef : new int[] {10, 40, 100, 200, 400}) {
                sql.execute("SET hnsw.ef_search = " + ef);
                run(db, queries, "", exact);
            }
            // a filter that keeps 1 percent of the rows
            sql.execute("SET hnsw.ef_search = 40");
            sql.execute("ANALYZE lab");
            // this table is small enough for PostgreSQL to prefer a plain scan, so force the index
            sql.execute("SET enable_seqscan = off");
            sql.execute("SET enable_sort = off");
            sql.execute("SET enable_bitmapscan = off");
            System.out.println("-- filter: tenant = 7");
            for (String mode : new String[] {"off", "relaxed_order", "strict_order"}) {
                sql.execute("SET hnsw.iterative_scan = " + mode);
                System.out.printf("iterative_scan %-14s ", mode);
                rows(db, queries, "WHERE tenant = 7");
            }
            try (ResultSet r = sql.executeQuery("SELECT pg_size_pretty(pg_table_size('lab')), pg_size_pretty(pg_indexes_size('lab'))")) {
                r.next();
                System.out.println("table " + r.getString(1) + ", indexes " + r.getString(2));
            }
        }
    }

    static List<List<Integer>> run(Connection db, List<PGvector> queries, String where, List<List<Integer>> exact) throws Exception {
        List<List<Integer>> results = new ArrayList<>();
        long start = System.nanoTime();
        try (PreparedStatement select = db.prepareStatement("SELECT id FROM lab " + where + " ORDER BY embedding <=> ? LIMIT 10")) {
            for (PGvector query : queries) {
                select.setObject(1, query);
                List<Integer> ids = new ArrayList<>();
                try (ResultSet r = select.executeQuery()) {
                    while (r.next()) {
                        ids.add(r.getInt(1));
                    }
                }
                results.add(ids);
            }
        }
        double ms = (System.nanoTime() - start) / 1e6 / queries.size();
        if (exact == null) {
            System.out.printf("exact search            %.1f ms%n", ms);
        } else {
            int found = 0;
            for (int i = 0; i < results.size(); i++) {
                var hits = new HashSet<>(results.get(i));
                hits.retainAll(exact.get(i));
                found += hits.size();
            }
            try (ResultSet r = db.createStatement().executeQuery("SHOW hnsw.ef_search")) {
                r.next();
                System.out.printf("HNSW, ef_search %-4s    %.1f ms, recall@10 %.2f%n", r.getString(1), ms, found / (10.0 * queries.size()));
            }
        }
        return results;
    }

    static void rows(Connection db, List<PGvector> queries, String where) throws Exception {
        int rows = 0;
        long start = System.nanoTime();
        try (PreparedStatement select = db.prepareStatement("SELECT id FROM lab " + where + " ORDER BY embedding <=> ? LIMIT 10")) {
            for (PGvector query : queries) {
                select.setObject(1, query);
                try (ResultSet r = select.executeQuery()) {
                    while (r.next()) {
                        rows++;
                    }
                }
            }
        }
        System.out.printf("rows per query: %.1f of 10, %.1f ms%n", rows / (double) queries.size(), (System.nanoTime() - start) / 1e6 / queries.size());
    }

    /** A random vector near a topic. */
    static float[] noise(Random random, float[] topic, float strength) {
        float[] v = new float[DIMENSIONS];
        for (int i = 0; i < DIMENSIONS; i++) {
            v[i] = topic[i] + strength * (float) random.nextGaussian();
        }
        return v;
    }
}

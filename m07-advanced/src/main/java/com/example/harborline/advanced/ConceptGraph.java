package com.example.harborline.advanced;

import java.util.List;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Component;

/**
 * A small GraphRAG: the vector search finds the entry points, the graph adds the articles that are connected to them.
 * An article mentions concepts, and two articles that mention the same rare concept belong together.
 */
@Component
class ConceptGraph {

    private final Neo4jClient neo4j;

    ConceptGraph(Neo4jClient neo4j) {
        this.neo4j = neo4j;
    }

    void addMention(String articleId, String title, String concept) {
        neo4j.query("""
                        MERGE (a:Article {id: $id}) SET a.title = $title
                        MERGE (c:Concept {name: $concept})
                        MERGE (a)-[:MENTIONS]->(c)
                        """)
                .bind(articleId).to("id").bind(title).to("title").bind(concept.toLowerCase()).to("concept")
                .run();
    }

    record Neighbour(String articleId, String via) {
    }

    /** Articles that share a concept with one of the given ones. Concepts that are everywhere connect nothing. */
    List<Neighbour> neighbours(List<String> articleIds, int limit) {
        return neo4j.query("""
                        MATCH (a:Article)-[:MENTIONS]->(c:Concept)<-[:MENTIONS]-(b:Article)
                        WHERE a.id IN $ids AND NOT b.id IN $ids
                          AND COUNT { (c)<-[:MENTIONS]-() } <= 5
                        RETURN b.id AS id, collect(DISTINCT c.name) AS via,
                               count(DISTINCT c) AS strength
                        ORDER BY strength DESC, id LIMIT $limit
                        """)
                .bind(articleIds).to("ids").bind(limit).to("limit")
                .fetchAs(Neighbour.class)
                .mappedBy((types, row) -> new Neighbour(row.get("id").asString(), String.join(", ", row.get("via").asList(v -> v.asString()))))
                .all().stream().toList();
    }
}

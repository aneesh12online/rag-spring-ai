package com.example.harborline.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Splits an article at its level 2 headings. Every chunk starts with the title of the article and the heading,
 * so it can be understood alone. Sections that are too long are split again by tokens.
 */
public class SectionSplitter {

    private final TokenTextSplitter tokenSplitter;

    public SectionSplitter() {
        this(200);
    }

    public SectionSplitter(int maxTokens) {
        this.tokenSplitter = TokenTextSplitter.builder().withChunkSize(maxTokens).withMinChunkSizeChars(100).build();
    }

    public List<Document> split(Article article) {
        List<Document> chunks = new ArrayList<>();
        for (String part : article.markdown().split("(?m)^(?=## )")) {
            boolean intro = part.startsWith("# ");
            String heading = intro ? "" : part.lines().findFirst().orElse("").substring(3).strip();
            String body = part.substring(part.indexOf('\n') + 1).strip();
            if (body.isEmpty()) {
                continue;
            }
            String prefix = heading.isEmpty() ? article.title() : article.title() + " > " + heading;
            for (Document piece : tokenSplitter.split(new Document(body))) {
                chunks.add(chunk(article, heading, prefix + "\n" + piece.getText(), chunks.size()));
            }
        }
        return chunks;
    }

    private static Document chunk(Article article, String heading, String text, int number) {
        // the same article and position always give the same id, so a second run replaces the first
        UUID id = UUID.nameUUIDFromBytes((article.id() + "#" + number).getBytes(UTF_8));
        return Document.builder().id(id.toString()).text(text).metadata(Map.of(
                "articleId", article.id(),
                "title", article.title(),
                "section", heading,
                "product", article.product(),
                "version", article.version(),
                "audience", article.audience(),
                "updated", article.updated().toString(),
                "chunk", number)).build();
    }

    /** All sample articles in chunks, ready for a vector store. */
    public static List<Document> helpCenter() {
        SectionSplitter splitter = new SectionSplitter();
        return HelpCenter.articles().stream().flatMap(a -> splitter.split(a).stream()).toList();
    }
}

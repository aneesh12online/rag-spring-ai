package com.example.harborline.ingestion;

import com.example.harborline.common.Article;
import com.example.harborline.common.HelpCenter;
import com.example.harborline.common.SectionSplitter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.ExtractedTextFormatter;
import org.springframework.ai.reader.jsoup.JsoupDocumentReader;
import org.springframework.ai.reader.jsoup.config.JsoupDocumentReaderConfig;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Extract and transform: turns a file of any supported type into chunks. */
@Component
class SourceReader {

    private final SectionSplitter sections = new SectionSplitter();
    private final TokenTextSplitter tokens = TokenTextSplitter.builder()
            .withChunkSize(200).withChunkOverlap(30).withMinChunkSizeChars(100).build();

    List<Document> read(String name, Resource file) {
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase();
        return switch (extension) {
            case "md" -> markdown(file);
            case "pdf" -> tokens.split(pdf(file));
            case "html", "htm" -> tokens.split(html(file));
            case "docx", "pptx", "odt", "txt" -> tokens.split(new TikaDocumentReader(file).get());
            default -> throw new UnsupportedSourceException(name);
        };
    }

    /** Our own articles have front matter and headings, so we can cut them at the right places. */
    private List<Document> markdown(Resource file) {
        Article article = HelpCenter.read(file);
        return sections.split(article);
    }

    /** One document per page, so the page number becomes metadata. Headers and footers are cut off. */
    private List<Document> pdf(Resource file) {
        var config = PdfDocumentReaderConfig.builder()
                .withPageTopMargin(50)
                .withPageBottomMargin(50)
                .withPageExtractedTextFormatter(ExtractedTextFormatter.builder().build())
                .build();
        return new PagePdfDocumentReader(file, config).get().stream()
                .map(page -> page.mutate().text(tidy(page.getText())).build())
                .toList();
    }

    /** The PDF reader keeps the layout of the page, and with it long runs of spaces between words. */
    private static String tidy(String text) {
        return text.replaceAll("[ \\t]+", " ").replaceAll("\\n{3,}", "\n\n").strip();
    }

    /** Only the article element, without navigation, cookie banner and footer. */
    private List<Document> html(Resource file) {
        var config = JsoupDocumentReaderConfig.builder()
                .charset(UTF_8.name())
                .selector("article")
                .metadataTag("description")
                .build();
        return new JsoupDocumentReader(file, config).get();
    }

    static class UnsupportedSourceException extends RuntimeException {
        UnsupportedSourceException(String name) {
            super("No reader for " + name);
        }
    }

    /** Every chunk needs these entries, wherever it comes from. */
    static Document withSource(Document chunk, String source, int number, Map<String, Object> defaults) {
        var metadata = new HashMap<>(defaults);
        metadata.putAll(chunk.getMetadata());
        metadata.put("source", source);
        metadata.put("chunk", number);
        String id = UUID.nameUUIDFromBytes((source + "#" + number).getBytes(UTF_8)).toString();
        return Document.builder().id(id).text(chunk.getText()).metadata(metadata).build();
    }
}

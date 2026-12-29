package com.example.harborline.ingestion;

import com.example.harborline.common.HelpCenter;
import com.example.harborline.common.ScriptedChatModel;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.model.transformer.KeywordMetadataEnricher;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static com.example.harborline.ingestion.IngestionService.Result.ADDED;
import static com.example.harborline.ingestion.IngestionService.Result.UNCHANGED;
import static com.example.harborline.ingestion.IngestionService.Result.UPDATED;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "spring.ai.model.chat=none")
@AutoConfigureMockMvc
@Import(TestInfrastructure.class)
class IngestionTest {

    @Autowired
    IngestionService ingestion;
    @Autowired
    VectorStore vectorStore;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvcTester mvc;

    @BeforeEach
    void empty() {
        jdbc.sql("truncate ingested_source, vector_store").update();
    }

    @Test
    void a_second_run_does_nothing_and_a_change_replaces_the_chunks() {
        byte[] first = article("## One\nFirst text.\n\n## Two\nSecond text.");
        assertThat(ingestion.ingest("a.md", first, "public")).isEqualTo(ADDED);
        assertThat(ingestion.ingest("a.md", first, "public")).isEqualTo(UNCHANGED);
        assertThat(chunkCount()).isEqualTo(2);

        assertThat(ingestion.ingest("a.md", article("## One\nNew text."), "public")).isEqualTo(UPDATED);

        assertThat(chunkCount()).isEqualTo(1);
        assertThat(search("text")).singleElement().extracting(Document::getText).asString().contains("New text.");
    }

    @Test
    void when_the_store_fails_the_old_chunks_survive() {
        ingestion.ingest("a.md", article("## One\nFirst text."), "public");
        jdbc.sql("""
                alter table vector_store add constraint no_poison
                check (content not like '%poison%')""").update();
        try {
            assertThatThrownBy(() -> ingestion.ingest("a.md", article("## One\npoison"), "public"));
            assertThat(search("text")).singleElement().extracting(Document::getText).asString().contains("First text.");
        } finally {
            jdbc.sql("alter table vector_store drop constraint no_poison").update();
        }
    }

    @Test
    void a_pdf_page_becomes_metadata() throws IOException {
        ingestion.ingest("terms.pdf", pdf("Drives are shipped within three days.", "The deposit is refunded after return."), "public");

        Document hit = search("When do I get the deposit back?").getFirst();
        assertThat(hit.getText()).contains("The deposit is refunded").doesNotContain("Harborline Terms 2026");
        assertThat(hit.getMetadata()).containsEntry("source", "terms.pdf").containsEntry("page_number", 2);
    }

    @Test
    void html_is_read_without_navigation() {
        String page = """
                <html><head><meta name="description" content="Release notes"><title>4.8</title></head>
                <body><nav>Home Products Login</nav><article><h1>Version 4.8</h1><p>The agent now supports FIDO2 keys.</p></article>
                <footer>Cookies</footer></body></html>""";
        ingestion.ingest("release-4.8.html", page.getBytes(UTF_8), "public");

        assertThat(search("hardware keys")).singleElement().satisfies(d -> {
            assertThat(d.getText()).contains("supports FIDO2").doesNotContain("Login", "Cookies");
            assertThat(d.getMetadata()).containsEntry("description", "Release notes");
        });
    }

    @Test
    void a_file_without_text_is_an_error_and_not_an_empty_success() throws IOException {
        byte[] scan = pdf("");
        assertThatThrownBy(() -> ingestion.ingest("scan.pdf", scan, "public")).hasMessageContaining("scanned");
    }

    @Test
    void upload_over_http() {
        var file = new MockMultipartFile("file", "note.txt", "text/plain", "Lunch is at noon in the harbour room.".getBytes());
        assertThat(mvc.post().multipart().uri("/sources").file(file)).bodyText().contains("ADDED");
        assertThat(search("lunch").getFirst().getMetadata()).containsEntry("audience", "internal");
        assertThat(mvc.delete().uri("/sources/note.txt")).hasStatusOk();
        assertThat(chunkCount()).isZero();

        var movie = new MockMultipartFile("file", "film.mp4", "video/mp4", new byte[10]);
        assertThat(mvc.post().multipart().uri("/sources").file(movie)).hasStatus(415);
    }

    @Test
    void folder_sync_follows_new_changed_and_deleted_files(@TempDir Path folder) throws IOException {
        var sync = new FolderSync(ingestion, folder);
        ingestion.ingest("upload.txt", "An upload stays.".getBytes(), "public");
        Files.write(folder.resolve("a.md"), article("## One\nFirst text."));
        Files.write(folder.resolve("broken.mp4"), new byte[10]);
        sync.sync();
        assertThat(ingestion.sources()).containsExactly("folder/a.md", "upload.txt");

        Files.delete(folder.resolve("a.md"));
        sync.sync();
        assertThat(ingestion.sources()).containsExactly("upload.txt");
        assertThat(chunkCount()).isEqualTo(1);

        Files.write(folder.resolve("b.md"), article("## One\nFirst text."));
        sync.sync();
        Files.delete(folder.resolve("b.md"));
        Files.delete(folder.resolve("broken.mp4"));
        sync.sync(); // an empty folder is suspicious, so nothing is removed
        assertThat(ingestion.sources()).containsExactly("folder/b.md", "upload.txt");
    }

    /** The general Markdown reader puts all rows of a table into one line. That is why we have our own splitter. */
    @Test
    void the_markdown_reader_flattens_tables() {
        var documents = new MarkdownDocumentReader("classpath:corpus/roles.md").get();
        assertThat(documents.getFirst().getText()).contains("| Role | Can do | |---|---| | Owner | everything");
    }

    @Test
    void keywords_from_a_chat_model() {
        var model = new ScriptedChatModel().answer("retention, legal hold, clean-up");
        var enricher = KeywordMetadataEnricher.builder(model).keywordCount(3).build();
        Document chunk = new Document("A legal hold stops the clean-up.");
        assertThat(enricher.apply(List.of(chunk)).getFirst().getMetadata())
                .containsEntry(KeywordMetadataEnricher.EXCERPT_KEYWORDS_METADATA_KEY, "retention, legal hold, clean-up");
    }

    private List<Document> search(String question) {
        return vectorStore.similaritySearch(question);
    }

    private int chunkCount() {
        return jdbc.sql("select count(*) from vector_store").query(Integer.class).single();
    }

    private static byte[] article(String body) {
        return ("---\nid: a\ntitle: A\nproduct: test\nversion: 4\naudience: public\nupdated: 2026-12-01\n---\n# A\n\n" + body).getBytes(UTF_8);
    }

    private static byte[] pdf(String... pages) throws IOException {
        try (PDDocument pdf = new PDDocument(); var out = new ByteArrayOutputStream()) {
            for (String text : pages) {
                PDPage page = new PDPage();
                pdf.addPage(page);
                if (text.isEmpty()) {
                    continue;
                }
                try (var content = new PDPageContentStream(pdf, page)) {
                    var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
                    line(content, font, 770, "Harborline Terms 2026");
                    line(content, font, 600, text);
                }
            }
            pdf.save(out);
            return out.toByteArray();
        }
    }

    private static void line(PDPageContentStream content, PDType1Font font, float y, String text) throws IOException {
        content.beginText();
        content.setFont(font, 12);
        content.newLineAtOffset(72, y);
        content.showText(text);
        content.endText();
    }
}

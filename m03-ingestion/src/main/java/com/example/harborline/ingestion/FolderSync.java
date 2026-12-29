package com.example.harborline.ingestion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Compares a folder with the store: new and changed files are read, files that are gone are removed. */
@Component
@EnableScheduling
@ConditionalOnProperty("harborline.folder")
class FolderSync {

    private static final Logger log = LoggerFactory.getLogger(FolderSync.class);
    private static final String PREFIX = "folder/";

    private final IngestionService ingestion;
    private final Path folder;

    FolderSync(IngestionService ingestion, @Value("${harborline.folder}") Path folder) {
        this.ingestion = ingestion;
        this.folder = folder;
    }

    @Scheduled(fixedDelayString = "${harborline.sync-interval:10m}")
    void sync() throws IOException {
        List<Path> files;
        try (var stream = Files.list(folder)) {
            files = stream.filter(Files::isRegularFile).sorted().toList();
        }
        Set<String> gone = new HashSet<>(ingestion.sources());
        gone.removeIf(source -> !source.startsWith(PREFIX)); // uploads belong to somebody else
        for (Path file : files) {
            String source = PREFIX + file.getFileName();
            gone.remove(source);
            try {
                ingestion.ingest(source, Files.readAllBytes(file), "public");
            } catch (RuntimeException e) {
                log.warn("Skipped {}: {}", source, e.getMessage()); // one bad file must not stop the others
            }
        }
        if (files.isEmpty() && !gone.isEmpty()) {
            log.error("The folder {} is empty. Is it mounted? Nothing is removed.", folder);
            return;
        }
        gone.forEach(ingestion::remove);
    }
}

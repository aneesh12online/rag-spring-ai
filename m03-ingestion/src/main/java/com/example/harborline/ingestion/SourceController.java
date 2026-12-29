package com.example.harborline.ingestion;

import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class SourceController {

    private final IngestionService ingestion;

    SourceController(IngestionService ingestion) {
        this.ingestion = ingestion;
    }

    @PostMapping("/sources")
    IngestionService.Result upload(
            @RequestParam MultipartFile file,
            @RequestParam(defaultValue = "internal") String audience) throws IOException {
        return ingestion.ingest(file.getOriginalFilename(), file.getBytes(), audience);
    }

    @DeleteMapping("/sources/{name}")
    IngestionService.Result remove(@PathVariable String name) {
        return ingestion.remove(name);
    }

    @ExceptionHandler(SourceReader.UnsupportedSourceException.class)
    ProblemDetail unsupported(SourceReader.UnsupportedSourceException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNSUPPORTED_MEDIA_TYPE, e.getMessage());
    }
}

package com.example.harborline.modular;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.ai.document.Document;

/** Writes the context as [1], [2], ... so that the model can name its sources. */
class NumberedSources implements Function<List<Document>, String> {

    @Override
    public String apply(List<Document> documents) {
        return IntStream.range(0, documents.size())
                .mapToObj(i -> "[%d] (updated %s) %s".formatted(i + 1,
                        documents.get(i).getMetadata().get("updated"), documents.get(i).getText()))
                .collect(Collectors.joining("\n\n"));
    }
}

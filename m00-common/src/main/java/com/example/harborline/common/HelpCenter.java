package com.example.harborline.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Reads the sample articles from the classpath. */
public final class HelpCenter {

    private HelpCenter() {
    }

    public static List<Article> articles() {
        try {
            Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath*:corpus/*.md");
            return Arrays.stream(files).map(HelpCenter::read).sorted((a, b) -> a.id().compareTo(b.id())).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Article read(Resource file) {
        try {
            return parse(file.getContentAsString(UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The front matter is the block between the first two lines that consist of three hyphens. */
    public static Article parse(String text) {
        String[] parts = text.split("(?m)^---$", 3);
        Map<String, String> front = new HashMap<>();
        parts[1].strip().lines().forEach(line -> {
            String[] pair = line.split(":", 2);
            front.put(pair[0].strip(), pair[1].strip().replace("\"", ""));
        });
        return new Article(front.get("id"), front.get("title"), front.get("product"),
                Integer.parseInt(front.get("version")), front.get("audience"),
                LocalDate.parse(front.get("updated")), parts[2].strip());
    }
}

package com.example.harborline.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Questions with known answers. The file golden.tsv is written by hand and reviewed like code. */
public final class GoldenSet {

    /**
     * @param kind paraphrase, keyword, fact, multi (needs two articles) or none (no answer exists)
     * @param relevant the ids of the articles that contain the answer
     * @param mustContain a correct answer contains at least one of these texts
     */
    public record Case(String id, String kind, String question, Set<String> relevant, List<String> mustContain) {
        public boolean answerable() {
            return !relevant.isEmpty();
        }
    }

    private GoldenSet() {
    }

    public static List<Case> all() {
        try {
            return new ClassPathResource("golden.tsv").getContentAsString(UTF_8).lines().skip(1)
                    .map(line -> line.split("\t", -1))
                    .map(c -> new Case(c[0], c[1], c[2], Set.copyOf(list(c[3], ",")), list(c[4], "\\|")))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static List<Case> answerable() {
        return all().stream().filter(Case::answerable).toList();
    }

    private static List<String> list(String cell, String separator) {
        return cell.isBlank() ? List.of() : Arrays.asList(cell.strip().split(separator));
    }
}

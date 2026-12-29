package com.example.harborline.production;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

/** Rules that hold for every answer, checked by ordinary code. */
@Component
class AnswerCheck {

    private static final Pattern URL = Pattern.compile("https?://[^\\s)>\\]]+");
    private static final Pattern NUMBER = Pattern.compile("(?<![\\w\\[.-])\\d+(?:[.,]\\d+)?");

    /** A link that is not in the sources was invented, or it was planted by somebody. */
    boolean hasForeignLink(String answer, List<Document> sources) {
        return URL.matcher(answer).results().map(m -> m.group())
                .anyMatch(url -> sources.stream().noneMatch(d -> d.getText().contains(url)));
    }

    /** Numbers in the answer that appear neither in the sources nor in the question. A signal for the log. */
    List<String> unknownNumbers(String question, String answer, List<Document> sources) {
        return NUMBER.matcher(answer).results().map(m -> m.group()).distinct()
                .filter(number -> !question.contains(number))
                .filter(number -> sources.stream().noneMatch(d -> d.getText().contains(number)))
                .toList();
    }
}

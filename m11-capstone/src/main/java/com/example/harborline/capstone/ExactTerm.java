package com.example.harborline.capstone;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds something in a question that must be matched letter by letter: an error code, a header, a command. */
final class ExactTerm {

    private static final Pattern CODE = Pattern.compile("[A-Za-z]+(?:[-_][A-Za-z0-9]+)+");

    private ExactTerm() {
    }

    static String in(String text) {
        Matcher matcher = CODE.matcher(text);
        while (matcher.find()) {
            String term = matcher.group();
            // a digit, an underscore or a capital in the middle: not an ordinary word such as "bare-metal"
            if (term.matches(".*(\\d|_|[-_][A-Z]).*")) {
                return term.replace("\\", "").replace("%", "").replace("_", "\\_");
            }
        }
        return "";
    }
}

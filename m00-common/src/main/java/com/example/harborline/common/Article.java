package com.example.harborline.common;

import java.time.LocalDate;

/** One article of the Harborline help center: the text and the facts from its front matter. */
public record Article(String id, String title, String product, int version, String audience,
                      LocalDate updated, String markdown) {
}

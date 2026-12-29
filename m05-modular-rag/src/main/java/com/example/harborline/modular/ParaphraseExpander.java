package com.example.harborline.modular;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.expansion.QueryExpander;

/** Like MultiQueryExpander, but it accepts blank lines, bullets and a wrong number of variants. */
class ParaphraseExpander implements QueryExpander {

    private final ChatClient chatClient;
    private final int variants;

    ParaphraseExpander(ChatClient.Builder builder, int variants) {
        this.chatClient = builder.build();
        this.variants = variants;
    }

    @Override
    public List<Query> expand(Query query) {
        List<Query> queries = new ArrayList<>();
        queries.add(query); // the words of the user always take part
        String answer = chatClient.prompt()
                .user(user -> user.text("""
                        Write {number} other ways to ask this question to the help center of a backup service.
                        Use different words. One question per line, nothing else.
                        Question: {query}
                        """).param("number", variants).param("query", query.text()))
                .call().content();
        if (answer != null) {
            answer.lines().map(line -> line.replaceFirst("^\\s*(?:[-*]|\\d+[.)])\\s*", "").strip())
                    .filter(line -> !line.isEmpty())
                    .limit(variants)
                    .forEach(line -> queries.add(query.mutate().text(line).build()));
        }
        return queries;
    }
}

package com.example.harborline.advanced;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

/** Checks the search result before answering, and searches once more with better words if it is not good enough. */
@Service
class CorrectiveRag {

    record Verdict(boolean sufficient, String betterQuery) {
    }

    record Answer(String text, int searches) {
    }

    private static final int MAX_SEARCHES = 2;

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    CorrectiveRag(ChatClient.Builder builder, VectorStore vectorStore) {
        this.chatClient = builder.clone().build();
        this.vectorStore = vectorStore;
    }

    Answer ask(String question) {
        String query = question;
        for (int search = 1; search <= MAX_SEARCHES; search++) {
            String context = search(query);
            Verdict verdict = judge(question, context);
            if (verdict.sufficient()) {
                return new Answer(answer(question, context), search);
            }
            if (verdict.betterQuery() == null || verdict.betterQuery().isBlank()) {
                break;
            }
            query = verdict.betterQuery();
        }
        // saying "I don't know" is a result, not a failure
        return new Answer("I could not find this in our help center.", MAX_SEARCHES);
    }

    private String search(String query) {
        List<Document> documents = vectorStore.similaritySearch(SearchRequest.builder()
                .query(query).topK(4).filterExpression("audience == 'public'").build());
        return documents.stream().map(Document::getText).collect(Collectors.joining("\n\n"));
    }

    private Verdict judge(String question, String context) {
        return chatClient.prompt()
                .user(user -> user.text("""
                        Do these texts contain the answer to the question?
                        If yes, set sufficient to true. If not, set it to false and write a better search query.

                        Question: {question}

                        Texts:
                        {context}
                        """).param("question", question).param("context", context))
                .call().entity(Verdict.class);
    }

    private String answer(String question, String context) {
        return chatClient.prompt()
                .user(user -> user.text("""
                        Answer the question with these texts and nothing else. At most three sentences.

                        Question: {question}

                        Texts:
                        {context}
                        """).param("question", question).param("context", context))
                .call().content();
    }
}

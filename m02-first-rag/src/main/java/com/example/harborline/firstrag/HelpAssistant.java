package com.example.harborline.firstrag;

import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

@Service
class HelpAssistant {

    private static final PromptTemplate PROMPT = new PromptTemplate("""
            Answer the question of a customer with the help articles below.

            Rules:
            - Use only the articles. If they do not contain the answer, reply exactly: \
            I could not find this in our help center.
            - Answer in at most three sentences. Keep numbers, names and menu paths \
            exactly as they are written.

            Articles:
            {question_answer_context}

            Question: {query}
            """);

    private final ChatClient chatClient;

    HelpAssistant(ChatClient.Builder builder, VectorStore vectorStore) {
        this.chatClient = builder
                .defaultAdvisors(QuestionAnswerAdvisor.builder(vectorStore)
                        .searchRequest(SearchRequest.builder()
                                .topK(5)
                                .similarityThreshold(0.3)
                                .filterExpression("audience == 'public'")
                                .build())
                        .promptTemplate(PROMPT)
                        .build())
                .build();
    }

    Answer ask(String question) {
        ChatResponse response = chatClient.prompt().user(question).call().chatResponse();
        List<Document> documents = response.getMetadata().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
        List<Source> sources = documents.stream().map(Source::of).toList();
        return new Answer(response.getResult().getOutput().getText(), sources);
    }

    record Answer(String text, List<Source> sources) {
    }

    record Source(String articleId, String title, String section, double score) {
        static Source of(Document document) {
            var metadata = document.getMetadata();
            return new Source((String) metadata.get("articleId"), (String) metadata.get("title"),
                    (String) metadata.get("section"), Math.round(document.getScore() * 100) / 100.0);
        }
    }
}

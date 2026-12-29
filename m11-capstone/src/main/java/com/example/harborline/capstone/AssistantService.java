package com.example.harborline.capstone;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
class AssistantService {

    private static final Pattern CITATION = Pattern.compile("\\[(\\d+)]");

    private final ChatClient chatClient;
    private final AccessRules access;
    private final AnswerCheck check;
    private final TraceLog trace;
    private final MeterRegistry meters;

    AssistantService(ChatClient assistantClient, AccessRules access, AnswerCheck check, TraceLog trace, MeterRegistry meters) {
        this.chatClient = assistantClient;
        this.access = access;
        this.check = check;
        this.trace = trace;
        this.meters = meters;
    }

    record Source(int number, String title, String articleId) {
    }

    record Answer(long id, String text, boolean answered, List<Source> sources) {
    }

    Answer ask(Authentication user, String conversation, String question) {
        ChatClientResponse response = chatClient.prompt().user(question)
                // the name of the user is part of the id, so nobody can read the conversation of somebody else
                .advisors(SessionAdvisors.session(user.getName() + ":" + conversation))
                .advisors(a -> a.param(KnowledgeRetriever.AUDIENCES, access.audiences(user)))
                .call().chatClientResponse();
        String text = response.chatResponse().getResult().getOutput().getText();
        List<Document> documents = (List<Document>) response.context()
                .getOrDefault(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT, List.of());

        String outcome = documents.isEmpty() ? "no_sources"
                : text.contains(AssistantConfig.NO_ANSWER) || hasNoWords(text) ? "declined" : "answered";
        if (check.hasForeignLink(text, documents)) {
            outcome = "blocked";
        }
        if (!outcome.equals("answered")) {
            text = AssistantConfig.NO_ANSWER;
        }
        meters.counter("rag.answers", "outcome", outcome).increment();
        long id = trace.save(user.getName(), question, text, outcome, documents);
        return new Answer(id, text, outcome.equals("answered"), cited(text, documents));
    }

    /** Small models sometimes answer with nothing but "[1]". */
    private static boolean hasNoWords(String text) {
        return CITATION.matcher(text).replaceAll("").isBlank();
    }

    private static List<Source> cited(String text, List<Document> documents) {
        return CITATION.matcher(text).results()
                .map(match -> Integer.parseInt(match.group(1))).distinct().sorted()
                .filter(n -> n >= 1 && n <= documents.size())
                .map(n -> new Source(n, (String) documents.get(n - 1).getMetadata().get("title"),
                        (String) documents.get(n - 1).getMetadata().get("articleId")))
                .toList();
    }
}

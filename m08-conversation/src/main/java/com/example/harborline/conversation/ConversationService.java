package com.example.harborline.conversation;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
class ConversationService {

    private static final Pattern CITATION = Pattern.compile("\\[(\\d+)]");

    private final ChatClient chatClient;

    ConversationService(ChatClient conversationClient) {
        this.chatClient = conversationClient;
    }

    record Source(int number, String title, String articleId) {
    }

    record Reply(String text, List<Source> sources) {
    }

    Reply ask(String conversationId, String question) {
        ChatClientResponse response = request(conversationId, question).call().chatClientResponse();
        String text = response.chatResponse().getResult().getOutput().getText();
        return new Reply(text, cited(text, response));
    }

    /** Sends the text while it is written, and the sources at the end. */
    Flux<ServerSentEvent<Object>> stream(String conversationId, String question) {
        StringBuilder text = new StringBuilder();
        return Flux.defer(() -> {
            Flux<ChatClientResponse> responses = request(conversationId, question).stream().chatClientResponse().cache();
            Flux<ServerSentEvent<Object>> words = responses
                    .mapNotNull(r -> r.chatResponse() == null || r.chatResponse().getResult() == null ? null
                            : r.chatResponse().getResult().getOutput().getText())
                    .filter(part -> !part.isEmpty())
                    .doOnNext(text::append)
                    .map(part -> event("text", part));
            Flux<ServerSentEvent<Object>> sources = responses.last()
                    .map(last -> event("sources", cited(text.toString(), last))).flux();
            return words.concatWith(sources)
                    .onErrorResume(e -> Flux.just(event("error", "The answer could not be completed.")));
        });
    }

    private ChatClient.ChatClientRequestSpec request(String conversationId, String question) {
        return chatClient.prompt().user(question).advisors(SessionAdvisors.session(conversationId));
    }

    /** Only the sources that the text really cites. A number that does not exist is ignored. */
    private static List<Source> cited(String text, ChatClientResponse response) {
        List<Document> documents = (List<Document>) response.context()
                .getOrDefault(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT, List.of());
        return CITATION.matcher(text).results()
                .map(match -> Integer.parseInt(match.group(1))).distinct().sorted()
                .filter(number -> number >= 1 && number <= documents.size())
                .map(number -> {
                    var metadata = documents.get(number - 1).getMetadata();
                    return new Source(number, (String) metadata.get("title"), (String) metadata.get("articleId"));
                }).toList();
    }

    private static ServerSentEvent<Object> event(String name, Object data) {
        return ServerSentEvent.builder().event(name).data(data).build();
    }
}

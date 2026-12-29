package com.example.harborline.common;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/** A chat model for tests: it records every prompt and answers with a function you provide. */
public class ScriptedChatModel implements ChatModel {

    private final List<Prompt> prompts = new CopyOnWriteArrayList<>();
    private volatile Function<String, String> script = prompt -> "ok";

    /** The function receives the complete prompt text and returns the answer. */
    public ScriptedChatModel answer(Function<String, String> script) {
        this.script = script;
        return this;
    }

    public ScriptedChatModel answer(String text) {
        return answer(prompt -> text);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        return response(script.apply(prompt.getContents()));
    }

    /** Streams the answer word by word. */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        prompts.add(prompt);
        return Flux.fromArray(script.apply(prompt.getContents()).split("(?<= )")).map(this::response);
    }

    private ChatResponse response(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    public String lastPrompt() {
        return prompts.getLast().getContents();
    }

    public List<String> prompts() {
        return prompts.stream().map(Prompt::getContents).toList();
    }

    public void reset() {
        prompts.clear();
        script = prompt -> "ok";
    }
}

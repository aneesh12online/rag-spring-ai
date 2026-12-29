package com.example.harborline.modular;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AskController {

    private final ModularAssistant assistant;

    AskController(ModularAssistant assistant) {
        this.assistant = assistant;
    }

    @GetMapping("/ask")
    String ask(@RequestParam String question) {
        var answer = assistant.ask(question);
        StringBuilder text = new StringBuilder(answer.text()).append('\n');
        for (int i = 0; i < answer.sources().size(); i++) {
            var metadata = answer.sources().get(i).getMetadata();
            text.append("[%d] %s > %s%n".formatted(i + 1, metadata.get("title"), metadata.get("section")));
        }
        return text.toString();
    }
}

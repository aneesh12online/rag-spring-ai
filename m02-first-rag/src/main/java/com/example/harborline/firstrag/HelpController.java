package com.example.harborline.firstrag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HelpController {

    private final HelpAssistant assistant;

    HelpController(HelpAssistant assistant) {
        this.assistant = assistant;
    }

    record Question(@NotBlank @Size(max = 500) String text) {
    }

    @PostMapping("/ask")
    HelpAssistant.Answer ask(@Valid @RequestBody Question question) {
        return assistant.ask(question.text());
    }
}

package com.example.harborline.capstone;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AssistantController {

    private final AssistantService service;
    private final TraceLog trace;

    AssistantController(AssistantService service, TraceLog trace) {
        this.service = service;
        this.trace = trace;
    }

    record Message(@NotBlank @Size(max = 500) String text) {
    }

    record Feedback(boolean helpful) {
    }

    @PostMapping("/conversations/{id}/messages")
    AssistantService.Answer ask(@PathVariable String id, @Valid @RequestBody Message message, Authentication user) {
        return service.ask(user, id, message.text());
    }

    @PutMapping("/answers/{id}/feedback")
    ResponseEntity<Void> feedback(@PathVariable long id, @RequestBody Feedback feedback, Authentication user) {
        boolean saved = trace.feedback(user.getName(), id, feedback.helpful());
        return saved ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @GetMapping("/open-questions")
    @PreAuthorize("hasRole('STAFF')")
    List<String> openQuestions() {
        return trace.openQuestions();
    }
}

package com.example.harborline.conversation;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
class ConversationController {

    private final ConversationService service;

    ConversationController(ConversationService service) {
        this.service = service;
    }

    record Message(String text) {
    }

    @PostMapping("/conversations/{id}/messages")
    ConversationService.Reply ask(@PathVariable String id, @RequestBody Message message) {
        return service.ask(id, message.text());
    }

    @PostMapping(path = "/conversations/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    Flux<ServerSentEvent<Object>> stream(@PathVariable String id, @RequestBody Message message) {
        return service.stream(id, message.text());
    }
}

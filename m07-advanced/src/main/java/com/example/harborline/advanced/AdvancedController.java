package com.example.harborline.advanced;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** For trying the patterns with a real model. */
@RestController
class AdvancedController {

    private final QuestionRouter router;
    private final CorrectiveRag corrective;
    private final AgenticAssistant agent;

    AdvancedController(QuestionRouter router, CorrectiveRag corrective, AgenticAssistant agent) {
        this.router = router;
        this.corrective = corrective;
        this.agent = agent;
    }

    @GetMapping("/route")
    QuestionRouter.Route route(@RequestParam String question) {
        return router.route(question);
    }

    @GetMapping("/corrective")
    CorrectiveRag.Answer corrective(@RequestParam String question) {
        return corrective.ask(question);
    }

    @GetMapping("/agent")
    String agent(@RequestParam String question) {
        return agent.ask(question);
    }
}

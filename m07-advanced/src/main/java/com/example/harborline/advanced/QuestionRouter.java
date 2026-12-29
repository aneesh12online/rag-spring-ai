package com.example.harborline.advanced;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/** Decides where a question goes before anything is searched. */
@Component
class QuestionRouter {

    enum Route {
        /** answered from the articles */ HELP_CENTER,
        /** needs live data of the account */ ACCOUNT,
        /** greetings and thanks */ SMALL_TALK,
        /** goes to a person */ HUMAN
    }

    record Decision(Route route) {
    }

    private final ChatClient chatClient;

    QuestionRouter(ChatClient.Builder builder) {
        this.chatClient = builder.clone().build();
    }

    Route route(String question) {
        try {
            Decision decision = chatClient.prompt()
                    .user(user -> user.text("""
                            Choose the route for a message to the support of a backup service.
                            HELP_CENTER: how something works, prices, rules, errors
                            ACCOUNT: the state of the customer's own devices, backups or invoices
                            SMALL_TALK: greetings and thanks
                            HUMAN: complaints, legal threats, a request for a person
                            Message: {question}
                            """).param("question", question))
                    .call().entity(Decision.class);
            return decision == null || decision.route() == null ? Route.HELP_CENTER : decision.route();
        } catch (RuntimeException e) {
            return Route.HELP_CENTER; // searching once too often does no harm
        }
    }
}

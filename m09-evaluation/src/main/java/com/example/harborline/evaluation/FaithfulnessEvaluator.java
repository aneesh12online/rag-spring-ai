package com.example.harborline.evaluation;

import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;

/** Like FactCheckingEvaluator, but it asks for a reason first and does not depend on the exact word "yes". */
class FaithfulnessEvaluator implements Evaluator {

    record Judgement(String reason, boolean supported) {
    }

    private final ChatClient judge;

    FaithfulnessEvaluator(ChatClient.Builder builder) {
        this.judge = builder.build();
    }

    @Override
    public EvaluationResponse evaluate(EvaluationRequest request) {
        Judgement judgement = judge.prompt()
                .user(user -> user.text("""
                        You check the answer of an assistant against its sources.
                        First compare every number, name and condition in the answer with the sources, in one or two sentences.
                        Then set supported to true only if the sources state everything that the answer says.

                        Sources:
                        {sources}

                        Answer:
                        {answer}
                        """)
                        .param("sources", doGetSupportingData(request))
                        .param("answer", request.getResponseContent()))
                .call().entity(Judgement.class);
        boolean pass = judgement != null && judgement.supported();
        return new EvaluationResponse(pass, judgement == null ? "no judgement" : judgement.reason(), Map.of());
    }
}

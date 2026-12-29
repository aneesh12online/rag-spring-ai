package com.example.harborline.evaluation;

import com.example.harborline.common.GoldenSet;
import com.example.harborline.common.RetrievalMetrics;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Runs all golden questions against a real model and writes a report. Start it with the profile "report". */
@Component
@Profile("report")
@Order(2) // after the loader
class EvaluationReport implements ApplicationRunner {

    private final AssistantUnderTest assistant;
    private final FaithfulnessEvaluator faithfulness;

    EvaluationReport(AssistantUnderTest assistant, ChatClient.Builder judge) {
        this.assistant = assistant;
        this.faithfulness = new FaithfulnessEvaluator(judge.clone());
    }

    record Row(GoldenSet.Case question, String answer, boolean correct, boolean faithful, String reason, long millis) {
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Path file = Path.of("target", "evaluation.md");
        List<Row> rows = new ArrayList<>();
        for (GoldenSet.Case c : GoldenSet.all()) {
            long start = System.nanoTime();
            var answer = assistant.answer(c.question());
            long millis = (System.nanoTime() - start) / 1_000_000;
            boolean declined = answer.text().contains("could not find");
            boolean correct = c.answerable() ? !declined && containsAny(answer.text(), c.mustContain()) : declined;
            // there is nothing to check when the assistant declined
            var judgement = declined ? null : faithfulness.evaluate(
                    new EvaluationRequest(c.question(), answer.documents(), answer.text()));
            rows.add(new Row(c, answer.text(), correct, declined || judgement.isPass(),
                    declined ? "declined" : judgement.getFeedback(), millis));
            Files.writeString(file, table(rows));
        }
        Files.writeString(file, summary(rows) + table(rows));
        System.out.println(summary(rows));
    }

    private String summary(List<Row> rows) {
        var answerable = rows.stream().filter(r -> r.question().answerable()).toList();
        var others = rows.stream().filter(r -> !r.question().answerable()).toList();
        return """
                retrieval    %s
                correct      %d of %d answerable questions
                declined     %d of %d questions without an answer
                faithful     %d of %d answers
                median time  %d ms

                """.formatted(RetrievalMetrics.of(GoldenSet.answerable(), assistant::retrieve),
                answerable.stream().filter(Row::correct).count(), answerable.size(),
                others.stream().filter(Row::correct).count(), others.size(),
                rows.stream().filter(Row::faithful).count(), rows.size(),
                rows.stream().map(Row::millis).sorted().toList().get(rows.size() / 2));
    }

    private static String table(List<Row> rows) {
        StringBuilder table = new StringBuilder("| id | correct | faithful | ms | question | answer | judge |\n|---|---|---|---|---|---|---|\n");
        rows.forEach(r -> table.append("| %s | %s | %s | %d | %s | %s | %s |%n".formatted(r.question().id(), r.correct(),
                r.faithful(), r.millis(), r.question().question(), flat(r.answer()), flat(r.reason()))));
        return table.toString();
    }

    private static String flat(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").replace("|", "/");
    }

    static boolean containsAny(String answer, List<String> expected) {
        return expected.stream().anyMatch(e -> answer.toLowerCase().contains(e.toLowerCase()));
    }
}

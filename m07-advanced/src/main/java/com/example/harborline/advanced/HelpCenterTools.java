package com.example.harborline.advanced;

import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;

/** The search as a tool: the model decides if, how often and with which words it searches. */
@Component
class HelpCenterTools {

    private final VectorStore vectorStore;

    HelpCenterTools(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    record Hit(String article, String text) {
    }

    @Tool(description = """
            Searches the help center of Harborline and returns the best matching sections.
            Use short, specific queries. Search again with other words if the result does not answer the question.
            For a question with two parts, search once for each part.""")
    List<Hit> searchHelpCenter(@ToolParam(description = "what to look for, in English") String query) {
        return vectorStore.similaritySearch(SearchRequest.builder()
                        .query(query).topK(3).filterExpression("audience == 'public'").build()).stream()
                .map(HelpCenterTools::hit).toList();
    }

    @Tool(description = "State of the last backup of one device of this customer")
    String lastBackup(@ToolParam(description = "name of the device") String device) {
        return Map.of("laptop-anna", "failed today at 09:12 with error HL-5103", "server-1", "finished today at 08:00")
                .getOrDefault(device, "There is no device with this name");
    }

    private static Hit hit(Document document) {
        return new Hit((String) document.getMetadata().get("title"), document.getText());
    }
}

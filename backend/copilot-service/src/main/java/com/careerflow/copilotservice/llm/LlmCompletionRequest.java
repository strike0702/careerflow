package com.careerflow.copilotservice.llm;

import java.util.List;
import java.util.Map;

public record LlmCompletionRequest(
    String systemPrompt,
    List<LlmMessage> history,
    List<Map<String, Object>> toolSchemas,
    String forcedToolName
) {
    public LlmCompletionRequest(String systemPrompt, List<LlmMessage> history, List<Map<String, Object>> toolSchemas) {
        this(systemPrompt, history, toolSchemas, null);
    }
}

package com.careerflow.copilotservice.llm;

public record LlmMessage(
    String role,
    String content,
    String toolCallId,
    String toolName,
    String toolArgumentsJson
) {
    public LlmMessage(String role, String content, String toolCallId, String toolName) {
        this(role, content, toolCallId, toolName, null);
    }

    public boolean isAssistantToolCall() {
        return "assistant".equals(role)
            && toolCallId != null
            && toolName != null
            && toolArgumentsJson != null;
    }
}

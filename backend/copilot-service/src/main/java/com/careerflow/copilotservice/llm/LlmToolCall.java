package com.careerflow.copilotservice.llm;

public record LlmToolCall(
    String id,
    String name,
    String argumentsJson
) {
}

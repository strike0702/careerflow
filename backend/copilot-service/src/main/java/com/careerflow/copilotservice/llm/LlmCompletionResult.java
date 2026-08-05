package com.careerflow.copilotservice.llm;

import java.util.List;

public record LlmCompletionResult(
    String content,
    List<LlmToolCall> toolCalls
) {
}

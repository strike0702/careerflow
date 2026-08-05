package com.careerflow.copilotservice.conversation.dto;

import com.careerflow.copilotservice.conversation.model.MessageRole;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record MessageResponse(
    UUID id,
    MessageRole role,
    String content,
    String toolName,
    String toolCallId,
    Map<String, Object> toolArguments,
    Instant createdAt
) {
}

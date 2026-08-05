package com.careerflow.copilotservice.chat.dto;

import java.util.UUID;

public record ChatRequest(
    UUID conversationId,
    String message,
    String confirmationToken,
    String idempotencyKey,
    String timezone
) {
}

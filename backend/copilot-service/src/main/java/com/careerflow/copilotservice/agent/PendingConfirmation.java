package com.careerflow.copilotservice.agent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record PendingConfirmation(
    String token,
    String userId,
    UUID conversationId,
    String toolName,
    Map<String, Object> arguments,
    String idempotencyKey,
    String toolCallId,
    Instant expiresAt
) {
}

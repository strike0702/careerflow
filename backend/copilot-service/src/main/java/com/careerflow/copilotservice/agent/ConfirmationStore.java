package com.careerflow.copilotservice.agent;

import java.util.Map;
import java.util.UUID;

public interface ConfirmationStore {

    PendingConfirmation create(
        String userId,
        UUID conversationId,
        String toolName,
        Map<String, Object> arguments,
        String idempotencyKey,
        String toolCallId
    );

    PendingConfirmation consume(String userId, String token);
}

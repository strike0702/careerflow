package com.careerflow.copilotservice.agent.session;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ActionSession(
    String sessionId,
    String toolName,
    Map<String, Object> collectedArgs,
    List<String> missingSlots,
    List<String> askedSlots,
    int rounds,
    String lastQuestion,
    String openReason,
    UUID conversationId,
    Instant openedAt,
    Instant expiresAt
) {
    public ActionSession {
        collectedArgs = Map.copyOf(collectedArgs == null ? Map.of() : collectedArgs);
        missingSlots = List.copyOf(missingSlots == null ? List.of() : missingSlots);
        askedSlots = List.copyOf(askedSlots == null ? List.of() : askedSlots);
    }

    public boolean isOpen() {
        return !missingSlots.isEmpty() && Instant.now().isBefore(expiresAt);
    }
}

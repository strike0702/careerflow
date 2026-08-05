package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryConfirmationStore implements ConfirmationStore {

    private final ConcurrentHashMap<String, PendingConfirmation> pending = new ConcurrentHashMap<>();
    private final long ttlSeconds;

    public InMemoryConfirmationStore(CopilotProperties properties) {
        this.ttlSeconds = properties.getAgent().getConfirmationTtlSeconds();
    }

    @Override
    public PendingConfirmation create(
        String userId,
        UUID conversationId,
        String toolName,
        Map<String, Object> arguments,
        String idempotencyKey,
        String toolCallId
    ) {
        purgeExpired();
        String token = UUID.randomUUID().toString();
        PendingConfirmation confirmation = new PendingConfirmation(
            token,
            userId,
            conversationId,
            toolName,
            arguments,
            idempotencyKey,
            toolCallId,
            Instant.now().plusSeconds(ttlSeconds)
        );
        pending.put(token, confirmation);
        return confirmation;
    }

    @Override
    public PendingConfirmation consume(String userId, String token) {
        purgeExpired();
        PendingConfirmation confirmation = pending.remove(token);
        if (confirmation == null) {
            throw new IllegalArgumentException("Confirmation token is invalid or expired");
        }
        if (!confirmation.userId().equals(userId)) {
            throw new IllegalArgumentException("Confirmation token does not belong to this user");
        }
        if (confirmation.expiresAt().isBefore(Instant.now())) {
            throw new IllegalArgumentException("Confirmation token has expired");
        }
        return confirmation;
    }

    @Scheduled(fixedRate = 300_000)
    void evictExpiredConfirmations() {
        purgeExpired();
    }

    private void purgeExpired() {
        Instant now = Instant.now();
        pending.entrySet().removeIf(entry -> entry.getValue().expiresAt().isBefore(now));
    }
}

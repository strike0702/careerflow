package com.careerflow.copilotservice.tools;

import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryIdempotencyGuard implements IdempotencyGuard {

    private static final int TTL_SECONDS = 3600;

    private final Map<String, Instant> executedKeys = new ConcurrentHashMap<>();

    @Override
    public boolean tryReserve(String userId, String toolName, String idempotencyKey) {
        validateKey(idempotencyKey);
        String compositeKey = compositeKey(userId, toolName, idempotencyKey);
        Instant now = Instant.now();
        Instant previous = executedKeys.putIfAbsent(compositeKey, now);
        return previous == null;
    }

    @Override
    public void release(String userId, String toolName, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        executedKeys.remove(compositeKey(userId, toolName, idempotencyKey));
    }

    @Scheduled(fixedRate = 300_000)
    void evictExpiredKeys() {
        Instant cutoff = Instant.now().minusSeconds(TTL_SECONDS);
        executedKeys.entrySet().removeIf(entry -> entry.getValue().isBefore(cutoff));
    }

    private static void validateKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Write tools require an idempotency key");
        }
    }

    static String compositeKey(String userId, String toolName, String idempotencyKey) {
        return userId + ":" + toolName + ":" + idempotencyKey;
    }
}

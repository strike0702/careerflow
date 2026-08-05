package com.careerflow.copilotservice.shared.config;

import java.util.UUID;

public final class GuardrailRedisKeys {

    private static final String PREFIX = "copilot:";

    private GuardrailRedisKeys() {
    }

    public static String rateLimit(String userId) {
        return PREFIX + "rl:" + userId;
    }

    public static String idempotency(String userId, String toolName, String idempotencyKey) {
        return PREFIX + "idem:" + userId + ":" + toolName + ":" + idempotencyKey;
    }

    public static String confirmation(String token) {
        return PREFIX + "confirm:" + token;
    }

    public static String pendingToolCall(String userId, UUID conversationId) {
        return PREFIX + "pending:" + userId + ":" + conversationId;
    }

    public static String actionSession(String userId, UUID conversationId) {
        return PREFIX + "action-session:v3:" + userId + ":" + conversationId;
    }

    public static String llmRpm(String provider) {
        return PREFIX + "llm:" + provider + ":rpm";
    }

    public static String llmRpd(String provider, String utcDay) {
        return PREFIX + "llm:" + provider + ":rpd:" + utcDay;
    }

    public static String llmCooldown(String provider) {
        return PREFIX + "llm:" + provider + ":cooldown";
    }
}

package com.careerflow.copilotservice.tools;

import com.careerflow.copilotservice.shared.config.GuardrailRedisKeys;
import com.careerflow.copilotservice.shared.guardrails.GuardrailStoreUnavailableException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

public class RedisIdempotencyGuard implements IdempotencyGuard {

    private static final Duration TTL = Duration.ofHours(1);

    private final StringRedisTemplate redisTemplate;

    public RedisIdempotencyGuard(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryReserve(String userId, String toolName, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Write tools require an idempotency key");
        }
        String redisKey = GuardrailRedisKeys.idempotency(userId, toolName, idempotencyKey);
        try {
            Boolean reserved = redisTemplate.opsForValue().setIfAbsent(redisKey, "1", TTL);
            return Boolean.TRUE.equals(reserved);
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            throw new GuardrailStoreUnavailableException(
                "Write protection is temporarily unavailable. Please try again shortly.",
                ex
            );
        }
    }

    @Override
    public void release(String userId, String toolName, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        String redisKey = GuardrailRedisKeys.idempotency(userId, toolName, idempotencyKey);
        try {
            redisTemplate.delete(redisKey);
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            throw new GuardrailStoreUnavailableException(
                "Write protection is temporarily unavailable. Please try again shortly.",
                ex
            );
        }
    }
}

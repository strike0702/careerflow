package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.shared.config.GuardrailRedisKeys;
import com.careerflow.copilotservice.shared.guardrails.GuardrailStoreUnavailableException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public class RedisConfirmationStore implements ConfirmationStore {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public RedisConfirmationStore(StringRedisTemplate redisTemplate, CopilotProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        this.ttl = Duration.ofSeconds(properties.getAgent().getConfirmationTtlSeconds());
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
        String token = UUID.randomUUID().toString();
        PendingConfirmation confirmation = new PendingConfirmation(
            token,
            userId,
            conversationId,
            toolName,
            arguments,
            idempotencyKey,
            toolCallId,
            Instant.now().plus(ttl)
        );
        String redisKey = GuardrailRedisKeys.confirmation(token);
        try {
            Boolean stored = redisTemplate.opsForValue().setIfAbsent(redisKey, serialize(confirmation), ttl);
            if (!Boolean.TRUE.equals(stored)) {
                throw new IllegalStateException("Failed to store confirmation token");
            }
            return confirmation;
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            throw new GuardrailStoreUnavailableException(
                "Write confirmation is temporarily unavailable. Please try again shortly.",
                ex
            );
        }
    }

    @Override
    public PendingConfirmation consume(String userId, String token) {
        String redisKey = GuardrailRedisKeys.confirmation(token);
        try {
            String payload = redisTemplate.opsForValue().getAndDelete(redisKey);
            if (payload == null) {
                throw new IllegalArgumentException("Confirmation token is invalid or expired");
            }
            PendingConfirmation confirmation = deserialize(payload);
            if (!confirmation.userId().equals(userId)) {
                throw new IllegalArgumentException("Confirmation token does not belong to this user");
            }
            if (confirmation.expiresAt().isBefore(Instant.now())) {
                throw new IllegalArgumentException("Confirmation token has expired");
            }
            return confirmation;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            throw new GuardrailStoreUnavailableException(
                "Write confirmation is temporarily unavailable. Please try again shortly.",
                ex
            );
        }
    }

    private String serialize(PendingConfirmation confirmation) {
        try {
            return objectMapper.writeValueAsString(confirmation);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize confirmation token", ex);
        }
    }

    private PendingConfirmation deserialize(String payload) {
        try {
            return objectMapper.readValue(payload, PendingConfirmation.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize confirmation token", ex);
        }
    }
}

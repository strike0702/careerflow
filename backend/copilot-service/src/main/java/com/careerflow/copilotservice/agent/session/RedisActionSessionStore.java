package com.careerflow.copilotservice.agent.session;

import com.careerflow.copilotservice.shared.config.GuardrailRedisKeys;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

public class RedisActionSessionStore implements ActionSessionStore {

    private static final Logger log = LoggerFactory.getLogger(RedisActionSessionStore.class);
    private static final Duration TTL = Duration.ofMinutes(15);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisActionSessionStore(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void save(String userId, UUID conversationId, ActionSession session) {
        try {
            redisTemplate.opsForValue().set(
                GuardrailRedisKeys.actionSession(userId, conversationId),
                serialize(session),
                TTL
            );
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            log.warn("Failed to persist action session for user {} conversation {}", userId, conversationId, ex);
        }
    }

    @Override
    public Optional<ActionSession> load(String userId, UUID conversationId) {
        try {
            String payload = redisTemplate.opsForValue().get(GuardrailRedisKeys.actionSession(userId, conversationId));
            if (payload == null || payload.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(deserialize(payload));
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            log.warn("Failed to load action session for user {} conversation {}", userId, conversationId, ex);
            return Optional.empty();
        }
    }

    @Override
    public void clear(String userId, UUID conversationId) {
        try {
            redisTemplate.delete(GuardrailRedisKeys.actionSession(userId, conversationId));
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            log.warn("Failed to clear action session for user {} conversation {}", userId, conversationId, ex);
        }
    }

    private String serialize(ActionSession session) {
        try {
            return objectMapper.writeValueAsString(session);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize action session", ex);
        }
    }

    private ActionSession deserialize(String payload) {
        try {
            return objectMapper.readValue(payload, ActionSession.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize action session", ex);
        }
    }
}
